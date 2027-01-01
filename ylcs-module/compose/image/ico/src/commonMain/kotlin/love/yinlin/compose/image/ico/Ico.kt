package love.yinlin.compose.image.ico

import androidx.compose.runtime.Stable
import love.yinlin.bit.anyFlag
import love.yinlin.bit.bitMask
import love.yinlin.bit.pack
import love.yinlin.bit.ubyte3
import love.yinlin.exception.catchingError
import love.yinlin.compose.image.core.ImageCache
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.compose.image.core.ImageDecoder
import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.core.RasterImageFormat
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

@Stable
object Ico : RasterImageFormat, ImageFormatGroup {
    override val cache = ImageCache.Exact

    override fun matches(bytes: ByteArray): Boolean = bytes.size >= 6 && bytes[0] == 0.toByte() && bytes[1] == 0.toByte() && bytes[2] == 1.toByte() && bytes[3] == 0.toByte()

    override fun create(): ImageDecoder = ImageDecoder { request ->
        val context = request.raster
        val bytes = requireNotNull(request.input(0).readByteArray()) { "Raster decoding requires encoded bytes" }

        val input = ByteArrayIO(bytes)
        val entries = readEntries(input)
        val original = entries.maxBy { it.area }.size
        var failure: Throwable? = null
        val candidates = if (entries.size == 1) entries else entries.sortedWith(entryOrder(context.targetSize, context.scaleToFill))

        for (entry in candidates) {
            val error = catchingError {
                return@ImageDecoder if (entry.length >= 24 && bytes[entry.offset] == 0x89.toByte() && ImageProbe.matchSignature(bytes, entry.offset + 1, "PNG\r\n\u001a\n")) {
                    require(ImageProbe.matchSignature(bytes, entry.offset + 12, "IHDR"))
                    require(input.readInt(entry.offset + 16) == entry.size.width && input.readInt(entry.offset + 20) == entry.size.height)
                    context.decodeEncoded(input.readByteArray(entry.offset, entry.length), originalSize = original)
                }
                else context.decodePixels(readDib(input, entry), entry.size, original)
            }
            if (error is Error) throw error
            if (failure == null) failure = error
        }

        throw IllegalArgumentException("No decodable ICO entry", failure)
    }

    private fun readIcoRgb(input: ByteArrayIO, offset: Int): Int = input.readUByte(offset + 2).toUShort() pack input.readUShort(offset, Endian.LITTLE)

    private fun icoChannel(value: Int, mask: Int): Int {
        val shift = mask.countTrailingZeroBits()
        val maximum = (mask.toUInt() shr shift).toLong()
        val channel = ((value and mask).toUInt() shr shift).toLong()
        return ((channel * 255 + maximum / 2) / maximum).toInt()
    }

    fun readDib(input: ByteArrayIO, entry: IcoEntry): IntArray {
        val start = entry.offset
        val end = start + entry.length
        require(entry.length >= 12) { "Truncated ICO DIB" }

        val header = input.readInt(start, Endian.LITTLE)
        val core = header == 12
        require(core || (header >= 40 && header <= entry.length)) { "Unsupported ICO DIB header" }

        val width = entry.size.width
        val height = entry.size.height
        val dibWidth = if (core) input.readUShort(start + 4, Endian.LITTLE).toInt() else input.readInt(start + 4, Endian.LITTLE)
        val dibHeight = if (core) input.readUShort(start + 6, Endian.LITTLE).toInt() else input.readInt(start + 8, Endian.LITTLE)
        val planes = input.readUShort(start + if (core) 8 else 12, Endian.LITTLE).toInt()
        val depth = input.readUShort(start + if (core) 10 else 14, Endian.LITTLE).toInt()
        val compression = if (core) 0 else input.readInt(start + 16, Endian.LITTLE)

        require(dibWidth == width && (dibHeight == height * 2 || dibHeight == -height * 2) && planes == 1) { "ICO DIB dimensions do not match its directory" }
        require(depth in [1, 4, 8, 16, 24, 32]) { "Unsupported ICO DIB depth" }
        require(compression == 0 || ((depth == 16 || depth == 32) && (compression == 3 || compression == 6))) { "Unsupported ICO DIB compression" }

        val externalMasks = when {
            compression == 0 || header != 40 -> 0
            compression == 6 -> 16
            else -> 12
        }

        val masks: IntArray = if (compression != 0) {
            val count = if (compression == 6 || header >= 56) 4 else 3
            require(header + externalMasks >= 40 + count * 4 && entry.length >= 40 + count * 4)
            IntArray(4) {
                if (it < count) input.readInt(start + 40 + it * 4, Endian.LITTLE) else 0
            }
        }
        else if (depth == 16) [0x7c00, 0x03e0, 0x001f, 0]
        else [0xff0000, 0xff00, 0xff, 0xff000000.toInt()]

        var usedMask = 0
        for (index in masks.indices) {
            val mask = masks[index]
            if (index == 3 && mask == 0) continue
            require(mask != 0 && !usedMask.anyFlag(mask)) { "Invalid ICO DIB channel masks" }

            val shifted = mask.toUInt() shr mask.countTrailingZeroBits()
            require(shifted and (shifted + 1u) == 0u && (depth != 16 || mask ushr 16 == 0)) { "Invalid ICO DIB channel mask" }

            usedMask = usedMask or mask
        }

        val colorsUsed = if (core) 0 else input.readInt(start + 32, Endian.LITTLE)
        val paletteSize = if (depth <= 8 && colorsUsed == 0) 1 shl depth else colorsUsed
        require(paletteSize in 0 .. 256 && (depth > 8 || paletteSize <= (1 shl depth))) { "Invalid ICO DIB palette" }

        val paletteStride = if (core) 3 else 4
        val rowBytes = ((width * depth + 31) / 32) * 4
        val maskRowBytes = ((width + 31) / 32) * 4
        val pixelOffsetLong = start.toLong() + header + externalMasks + paletteSize * paletteStride
        require(pixelOffsetLong + rowBytes * height <= end) { "Truncated ICO DIB pixels" }

        val pixelOffset = pixelOffsetLong.toInt()
        val maskOffset = pixelOffset + rowBytes * height
        val maskPresent = maskRowBytes * height <= end - maskOffset
        require(maskPresent || (depth == 32 && end == maskOffset && masks[3] != 0)) { "Truncated ICO DIB transparency mask" }

        val paletteOffset = pixelOffset - paletteSize * paletteStride
        val palette = IntArray(if (depth <= 8) paletteSize else 0) {
            readIcoRgb(input, paletteOffset + it * paletteStride) or 0xff000000.toInt()
        }
        val pixels = IntArray(width * height)
        val hasAlphaChannel = (depth == 16 || depth == 32) && masks[3] != 0
        var hasAlpha = false

        if (depth == 32 && compression == 0) {
            var components = 0

            for (y in 0 ..< height) {
                val row = if (dibHeight > 0) height - 1 - y else y
                var offset = pixelOffset + row * rowBytes

                for (index in y * width ..< (y + 1) * width) {
                    val argb = input.readInt(offset, Endian.LITTLE)
                    pixels[index] = argb
                    components = components or argb
                    offset += Int.SIZE_BYTES
                }
            }
            hasAlpha = components ushr 24 != 0
        }
        else {
            for (y in 0 ..< height) {
                val row = if (dibHeight > 0) height - 1 - y else y
                val offset = pixelOffset + row * rowBytes

                for (x in 0 ..< width) {
                    val argb = when (depth) {
                        24 -> readIcoRgb(input, offset + x * 3) or 0xff000000.toInt()
                        16, 32 -> {
                            val value = if (depth == 16) input.readUShort(offset + x * 2, Endian.LITTLE).toInt() else input.readInt(offset + x * 4, Endian.LITTLE)
                            val alpha = if (hasAlphaChannel) icoChannel(value, masks[3]) else 255
                            alpha.toUByte().pack(icoChannel(value, masks[0]).toUByte(), icoChannel(value, masks[1]).toUByte(), icoChannel(value, masks[2]).toUByte())
                        }
                        else -> {
                            val bit = x * depth
                            val index = (input.readUByte(offset + bit / 8).toInt() shr (8 - depth - (bit % 8))) and depth.bitMask
                            require(index < palette.size) { "ICO DIB palette index out of range" }
                            palette[index]
                        }
                    }
                    pixels[y * width + x] = argb
                    if (hasAlphaChannel && argb.ubyte3 != 0u.toUByte()) hasAlpha = true
                }
            }
        }

        if (!hasAlpha) {
            for (y in 0 ..< height) {
                val row = if (dibHeight > 0) height - 1 - y else y
                val mask = maskOffset + row * maskRowBytes

                for (x in 0 ..< width) {
                    val transparent = maskPresent && input.readUByte(mask + x / 8).toInt().anyFlag(128 shr (x % 8))
                    val index = y * width + x
                    pixels[index] = if (transparent) 0 else pixels[index] or 0xff000000.toInt()
                }
            }
        }
        return pixels
    }

    fun readEntries(input: ByteArrayIO): List<IcoEntry> {
        require(matches(input.bytes)) { "Invalid ICO header" }

        val count = input.readUShort(4, Endian.LITTLE).toInt()
        val end = 6 + count * 16
        require(count > 0 && end <= input.size) { "Truncated ICO directory" }

        val entries = buildList {
            for (index in 0 ..< count) {
                val start = 6 + index * 16
                val length = input.readUInt(start + 8, Endian.LITTLE).toLong()
                val offset = input.readUInt(start + 12, Endian.LITTLE).toLong()
                if (length == 0L || offset < end || offset + length > input.size) continue
                val width = input.readUByte(start).toInt().takeIf { it != 0 } ?: 256
                val height = input.readUByte(start + 1).toInt().takeIf { it != 0 } ?: 256
                val depth = input.readUShort(start + 6, Endian.LITTLE).toInt()
                add(IcoEntry(ImageSize(width, height), depth, offset.toInt(), length.toInt()))
            }
        }

        require(entries.isNotEmpty()) { "ICO directory contains no valid entry" }

        return entries
    }

    fun entryOrder(target: ImageSize?, scaleToFill: Boolean): Comparator<IcoEntry> {
        if (target == null) return compareByDescending<IcoEntry> { it.area }.thenByDescending { it.depth }

        return compareBy<IcoEntry> { entry ->
            val horizontal = entry.size.width.toDouble() / target.width
            val vertical = entry.size.height.toDouble() / target.height

            val coverage = if (scaleToFill) minOf(horizontal, vertical) else maxOf(horizontal, vertical)
            if (coverage >= 1.0) 0.0 else 1.0 - coverage
        }.thenBy { it.area }.thenByDescending { it.depth }
    }
}
