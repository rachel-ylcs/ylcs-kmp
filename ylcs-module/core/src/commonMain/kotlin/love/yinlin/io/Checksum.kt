package love.yinlin.io

fun CRC32.calculate(data: ByteArray, start: Int = 0, end: Int = data.size): Int = update(data, start, end).value

fun Adler32.calculate(data: ByteArray, start: Int = 0, end: Int = data.size): Int = update(data, start, end).value
