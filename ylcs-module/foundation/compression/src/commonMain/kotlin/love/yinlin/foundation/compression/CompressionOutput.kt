package love.yinlin.foundation.compression

import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

internal class CompressionOutput private constructor(
    bytes: ByteArray,
    val start: Int,
    private val limit: Int,
    private val growable: Boolean,
) : CompressionDecodeOutput {
    constructor(limit: Int) : this(ByteArray(minOf(256, limit)), 0, limit, true)
    constructor(bytes: ByteArray, offset: Int, limit: Int) : this(bytes, offset, limit, false)

    private var io = ByteArrayIO(bytes)
    val bytes: ByteArray get() = io.bytes
    var position: Int = start
        private set
    override val size: Int get() = position - start
    val remainingCapacity: Int get() = if (growable) limit - size else minOf(limit - size, bytes.size - position)

    fun checkSize(expected: Int) {
        if (expected !in 0 .. limit) {
            throw CompressionException.OutputLimitExceeded("Decompressed data exceeds the configured limit")
        }
        if (!growable && expected > bytes.size - start) {
            throw CompressionException.OutputTooSmall("Destination buffer is too small")
        }
    }

    fun reserve(expected: Int) {
        if (!growable || expected <= bytes.size - start) return
        val capacity = minOf(limit.toLong(), expected.toLong()).toInt()
        if (capacity > bytes.size) {
            io = ByteArrayIO(if (position == 0) ByteArray(capacity) else bytes.copyOf(capacity))
        }
    }

    inline fun reserveInitial(expected: (Int) -> Int?) {
        if (!growable || position != 0) return
        val length = expected(limit) ?: return
        if (length <= limit) reserve(length)
    }

    private fun ensure(count: Int) {
        if (count < 0 || count > limit - size) {
            throw CompressionException.OutputLimitExceeded("Output exceeds the configured limit")
        }
        if (count > bytes.size - position) {
            if (!growable) throw CompressionException.OutputTooSmall("Destination buffer is too small")
            val capacity = maxOf(position.toLong() + count, maxOf(256L, bytes.size.toLong() * 2)).coerceAtMost(limit.toLong()).toInt()
            io = ByteArrayIO(bytes.copyOf(capacity))
        }
    }

    internal fun availableForDeflate(): Int {
        val remaining = limit - size
        if (growable && position == bytes.size && remaining > 0) ensure(minOf(remaining, 8192))
        return minOf(remaining, bytes.size - position)
    }

    internal fun commitDeflate(count: Int) {
        position += count
    }

    internal fun decodePlatform(
        backend: PlatformCompression,
        source: ByteArray,
        start: Int,
        end: Int,
        expected: Int,
    ): Int? = decodeExact(expected) { target, offset ->
        backend.decode(source, start, end, target, offset, expected)
    }

    internal inline fun decodeExact(
        expected: Int,
        decode: (ByteArray, Int) -> Int?,
    ): Int? {
        if (expected !in 1 .. remainingCapacity) return null
        reserve(size + expected)
        val consumed = decode(bytes, position) ?: return null
        position += expected
        return consumed
    }

    internal fun writeDecodedPlatform(bytes: ByteArray) {
        if (growable && position == 0) {
            checkSize(bytes.size)
            io = ByteArrayIO(bytes)
            position = bytes.size
        }
        else write(bytes, 0, bytes.size)
    }

    override fun writeByte(value: Int) {
        ensure(1)
        bytes[position++] = value.toByte()
    }

    fun writeShortLE(value: Int) {
        ensure(2)
        io.writeShort(position, value.toShort(), Endian.LITTLE)
        position += 2
    }

    fun writeIntLE(value: Int) {
        ensure(4)
        io.writeInt(position, value, Endian.LITTLE)
        position += 4
    }

    fun writeIntBE(value: Int) {
        ensure(4)
        io.writeInt(position, value, Endian.BIG)
        position += 4
    }

    override fun write(data: ByteArray, offset: Int, count: Int) {
        ensure(count)
        data.copyInto(bytes, position, offset, offset + count)
        position += count
    }

    override fun fill(value: Int, count: Int) {
        ensure(count)
        bytes.fill(value.toByte(), position, position + count)
        position += count
    }

    override fun copyMatch(distance: Int, count: Int, historyStart: Int) {
        if (distance <= 0 || distance > size - historyStart) throw CompressionException.InvalidData("Invalid match distance")
        ensure(count)
        if (distance == 1) bytes.fill(bytes[position - 1], position, position + count)
        else {
            var copied = minOf(distance, count)
            bytes.copyInto(bytes, position, position - distance, position - distance + copied)
            while (copied < count) {
                val length = minOf(copied, count - copied)
                bytes.copyInto(bytes, position + copied, position, position + length)
                copied += length
            }
        }
        position += count
    }

    private var checksumStart = 0
    private var checksum: ((ByteArray, Int, Int) -> Unit)? = null

    override fun startChecksum(update: (ByteArray, Int, Int) -> Unit) {
        checksumStart = position
        checksum = update
    }

    override fun finishChecksum() {
        checksum?.invoke(bytes, checksumStart, position)
        checksum = null
    }

    fun writeVarInt(value: Int) {
        var remaining = value
        while (remaining >= 0x80) {
            writeByte((remaining and 0x7F) or 0x80)
            remaining = remaining ushr 7
        }
        writeByte(remaining)
    }

    fun toByteArray(): ByteArray = if (start == 0 && position == bytes.size) bytes else bytes.copyOfRange(start, position)

    companion {
        internal inline fun decompressBytes(limit: Int, block: (CompressionOutput) -> Unit): ByteArray {
            val output = CompressionOutput(limit)
            block(output)
            return output.toByteArray()
        }

        internal inline fun writeInto(src: ByteArray, dst: ByteArray, offset: Int, limit: Int = Int.MAX_VALUE, block: (CompressionOutput) -> Unit): Int {
            if (src === dst) throw CompressionException.InvalidArgument("Source and destination must be different arrays")
            if (offset < 0 || offset > dst.size) throw CompressionException.InvalidArgument("Invalid destination offset")
            val output = CompressionOutput(dst, offset, limit)
            block(output)
            return output.size
        }
    }
}
