package love.yinlin.encoding

import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

private fun convertStringToUTF16(data: String, endian: Endian): ByteArray = ByteArrayIO(data.length * 2).write {
    for (index in data.indices) {
        val char = data[index]
        val result = when {
            char.isHighSurrogate() && (index + 1 == data.length || !data[index + 1].isLowSurrogate()) -> '\uFFFD'
            char.isLowSurrogate() && (index == 0 || !data[index - 1].isHighSurrogate()) -> '\uFFFD'
            else -> char
        }
        writeChar(index * 2, result, endian)
    }
}

private fun convertUTF16ToString(data: ByteArray, endian: Endian): String {
    val io = ByteArrayIO(data)
    val end = data.size and -2
    val chars = CharArray(data.size / 2 + (data.size and 1))
    var input = 0
    var output = 0
    while (input < end) {
        val char = io.readChar(input, endian)
        input += 2
        when {
            char.isHighSurrogate() -> {
                if (input < end) {
                    val next = io.readChar(input, endian)
                    if (next.isLowSurrogate()) {
                        chars[output++] = char
                        chars[output++] = next
                        input += 2
                    }
                    else chars[output++] = '\uFFFD'
                }
                else chars[output++] = '\uFFFD'
            }
            char.isLowSurrogate() -> chars[output++] = '\uFFFD'
            else -> chars[output++] = char
        }
    }
    if (input < data.size) chars[output] = '\uFFFD'
    return chars.concatToString()
}

internal fun convertStringToUTF16LE(data: String): ByteArray = convertStringToUTF16(data, Endian.LITTLE)
internal fun convertUTF16LEToString(data: ByteArray): String = convertUTF16ToString(data, Endian.LITTLE)

internal fun convertStringToUTF16BE(data: String): ByteArray = convertStringToUTF16(data, Endian.BIG)
internal fun convertUTF16BEToString(data: ByteArray): String = convertUTF16ToString(data, Endian.BIG)
