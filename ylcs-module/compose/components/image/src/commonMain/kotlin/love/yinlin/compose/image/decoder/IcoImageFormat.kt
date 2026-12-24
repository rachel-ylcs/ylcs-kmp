package love.yinlin.compose.image.decoder

import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.data.ImageDecodeOptions
import love.yinlin.exception.catchingError
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

@Stable
object IcoImageFormat : ImageFormat {
    override fun matches(bytes: ByteArray): Boolean =
        bytes.size >= 6 && bytes[0] == 0.toByte() && bytes[1] == 0.toByte() && bytes[2] == 1.toByte() && bytes[3] == 0.toByte()

    override fun open(bytes: ByteArray, options: ImageDecodeOptions): ImageDecoder {
        val input = ByteArrayIO(bytes)
        val entries = readIcoEntries(input)
        val original = entries.maxBy { it.area }.size
        val staticOptions = options.staticOptions()
        var failure: Throwable? = null
        for (entry in entries.sortedWith(icoEntryOrder(options))) {
            val error = catchingError {
                val decoder = if (entry.length >= 24 && bytes.matchesImageSignature(entry.offset + 1, "PNG\r\n\u001a\n") && bytes[entry.offset] == 0x89.toByte()) {
                    require(bytes.matchesImageSignature(entry.offset + 12, "IHDR"))
                    require(input.readInt(entry.offset + 16) == entry.size.width && input.readInt(entry.offset + 20) == entry.size.height)
                    PngImageFormat.open(input.readByteArray(entry.offset, entry.length), staticOptions)
                } else openIcoPixels(readIcoDib(input, entry), entry.size, staticOptions)
                return IcoImageDecoder(decoder, original)
            }
            if (error is Error) throw error
            if (failure == null) failure = error
        }
        throw IllegalArgumentException("No decodable ICO entry", failure)
    }
}

private class IcoImageDecoder(decoder: ImageDecoder, override val originalSize: IntSize) : ImageDecoder by decoder

internal data class IcoEntry(val size: IntSize, val depth: Int, val offset: Int, val length: Int) {
    val area: Int get() = size.width * size.height
}

internal fun readIcoEntries(input: ByteArrayIO): List<IcoEntry> {
    require(IcoImageFormat.matches(input.bytes)) { "Invalid ICO header" }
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
            add(IcoEntry(IntSize(width, height), depth, offset.toInt(), length.toInt()))
        }
    }
    require(entries.isNotEmpty()) { "ICO directory contains no valid entry" }
    return entries
}

internal fun icoEntryOrder(options: ImageDecodeOptions): Comparator<IcoEntry> {
    val target = options.targetSize ?: return compareByDescending<IcoEntry> { it.area }.thenByDescending { it.depth }
    return compareBy<IcoEntry> { entry ->
        val horizontal = entry.size.width.toDouble() / target.width
        val vertical = entry.size.height.toDouble() / target.height
        // 先选无需放大的条目，再取其中面积最小的；缺少足够尺寸时选最接近目标的条目。
        val coverage = if (options.scaleToFill) minOf(horizontal, vertical) else maxOf(horizontal, vertical)
        if (coverage >= 1.0) 0.0 else 1.0 - coverage
    }.thenBy { it.area }.thenByDescending { it.depth }
}

internal expect fun openIcoPixels(pixels: IntArray, original: IntSize, options: ImageDecodeOptions): ImageDecoder
