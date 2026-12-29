package love.yinlin.foundation.compression

import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

internal enum class PlatformCompressionFormat(val minEncodeSize: Int, val sampleBeforeEncoding: Boolean = false) {
    Lz4(256),
    Snappy(256),
    Zstandard(2048, sampleBeforeEncoding = true),
    Brotli(2048, sampleBeforeEncoding = true),
    Xz(2048, sampleBeforeEncoding = true),
}

internal interface PlatformCompression {
    /** Writes into a private compression buffer. */
    fun encode(source: ByteArray, target: ByteArray): Int? = null

    fun encodeTo(source: ByteArray, bound: Int, output: CompressionOutput): Boolean {
        val scratch = ByteArray(bound)
        val count = encode(source, scratch) ?: return false
        output.write(scratch, 0, count)
        return true
    }

    /** Writes at most [size] bytes. Returns the compressed bytes consumed on exact output. */
    fun decode(source: ByteArray, start: Int, end: Int, target: ByteArray, offset: Int, size: Int): Int? = null

    /** Decodes a complete input when the format has no up-front output size. */
    fun decode(source: ByteArray, limit: Int): ByteArray? = null
}

internal expect fun platformCompression(format: PlatformCompressionFormat): PlatformCompression?

internal inline fun compressPlatformBytes(
    source: ByteArray,
    bound: Int,
    format: PlatformCompressionFormat,
    fallback: (CompressionOutput) -> Unit,
): ByteArray {
    val bytes = ByteArray(bound)
    val count = platformEncoder(source, format)?.encode(source, bytes)
    if (count != null) return if (count == bytes.size) bytes else bytes.copyOf(count)
    val output = CompressionOutput(bytes, 0, Int.MAX_VALUE)
    fallback(output)
    return output.toByteArray()
}

internal inline fun CompressionOutput.compressPlatform(
    source: ByteArray,
    format: PlatformCompressionFormat,
    bound: () -> Int,
    fallback: (CompressionOutput) -> Unit,
) {
    val backend = platformEncoder(source, format)
    if (backend != null && backend.encodeTo(source, bound(), this)) return
    fallback(this)
}

internal fun platformEncoder(source: ByteArray, format: PlatformCompressionFormat): PlatformCompression? {
    if (source.size < format.minEncodeSize) return null
    val backend = platformCompression(format) ?: return null
    return if (!format.sampleBeforeEncoding || hasRepeatedCompressionWords(source)) backend else null
}

// Sample 256 four-byte words at two positions. The second region includes
// repetitions after binary records with power-of-two lengths.
internal fun hasRepeatedCompressionWords(source: ByteArray): Boolean {
    val input = ByteArrayIO(source)
    val fingerprints = IntArray(256)
    val secondRegion = (source.size - 1024) and -8
    var seenZero = false
    for (sample in 0 ..< 256) {
        val index = if (sample < 128) sample * 8 else secondRegion + (sample - 128) * 8
        val word = input.readInt(index, Endian.LITTLE)
        if (word == 0) {
            if (seenZero) return true
            seenZero = true
            continue
        }
        val slot = (word * -1640531535) ushr 24
        if (fingerprints[slot] == word) return true
        fingerprints[slot] = word
    }
    return false
}
