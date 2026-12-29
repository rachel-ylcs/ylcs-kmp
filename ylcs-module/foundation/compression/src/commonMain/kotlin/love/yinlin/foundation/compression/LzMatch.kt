package love.yinlin.foundation.compression

import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

internal fun lzHashShift(sourceSize: Int): Int =
    (sourceSize - 1).countLeadingZeroBits().coerceIn(16, 24)

/** The caller has matched the first four bytes and bounded both source ranges. */
internal fun lzMatchLength(io: ByteArrayIO, previous: Int, current: Int, limit: Int): Int {
    var length = 4
    val maxLength = limit - current
    while (maxLength - length >= 8) {
        val difference = io.readLong(previous + length, Endian.LITTLE) xor io.readLong(current + length, Endian.LITTLE)
        if (difference != 0L) return length + difference.countTrailingZeroBits() / 8
        length += 8
    }
    while (length < maxLength && io.bytes[previous + length] == io.bytes[current + length]) length++
    return length
}
