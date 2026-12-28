package love.yinlin.compose.image.ico

import love.yinlin.exception.catchingError
import love.yinlin.compose.image.core.ImageCache
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.compose.image.core.ImageDecoder
import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.RasterImageFormat
import love.yinlin.compose.image.core.matchesImageSignature
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

object Ico : RasterImageFormat, ImageFormatGroup {
    override val cache = ImageCache.Exact

    override fun matches(bytes: ByteArray): Boolean =
        bytes.size >= 6 && bytes[0] == 0.toByte() && bytes[1] == 0.toByte() && bytes[2] == 1.toByte() && bytes[3] == 0.toByte()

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
                return@ImageDecoder if (entry.length >= 24 && bytes[entry.offset] == 0x89.toByte() && bytes.matchesImageSignature(entry.offset + 1, "PNG\r\n\u001a\n")) {
                    require(bytes.matchesImageSignature(entry.offset + 12, "IHDR"))
                    require(input.readInt(entry.offset + 16) == entry.size.width && input.readInt(entry.offset + 20) == entry.size.height)
                    context.decodeEncoded(input.readByteArray(entry.offset, entry.length), originalSize = original)
                } else context.decodePixels(readIcoDib(input, entry), entry.size, original)
            }
            if (error is Error) throw error
            if (failure == null) failure = error
        }
        throw IllegalArgumentException("No decodable ICO entry", failure)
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
            // 先选无需放大的条目，再取其中面积最小的；缺少足够尺寸时选最接近目标的条目。
            val coverage = if (scaleToFill) minOf(horizontal, vertical) else maxOf(horizontal, vertical)
            if (coverage >= 1.0) 0.0 else 1.0 - coverage
        }.thenBy { it.area }.thenByDescending { it.depth }
    }
}
