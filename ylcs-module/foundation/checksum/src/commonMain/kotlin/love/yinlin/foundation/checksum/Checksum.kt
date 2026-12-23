package love.yinlin.foundation.checksum

fun CRC32.calculate(data: ByteArray, start: Int = 0, end: Int = data.size): Int = update(data, start, end).value

fun CRC64.calculate(data: ByteArray, start: Int = 0, end: Int = data.size): Long = update(data, start, end).value

fun Adler32.calculate(data: ByteArray, start: Int = 0, end: Int = data.size): Int = update(data, start, end).value
