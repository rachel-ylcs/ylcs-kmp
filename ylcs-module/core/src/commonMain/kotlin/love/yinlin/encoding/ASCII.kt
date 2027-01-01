package love.yinlin.encoding

internal fun convertStringToASCII(data: String): ByteArray {
    val bytes = ByteArray(data.length)
    var input = 0
    var output = 0
    while (input < data.length) {
        val char = data[input++]
        val code = char.code
        if (code < 0x80) bytes[output++] = code.toByte()
        else {
            if (char.isHighSurrogate() && input < data.length && data[input].isLowSurrogate()) input++
            bytes[output++] = 0x3F
        }
    }
    return if (output == bytes.size) bytes else bytes.copyOf(output)
}

internal fun convertASCIIToString(data: ByteArray): String {
    val chars = CharArray(data.size) { index ->
        val byte = data[index]
        if (byte >= 0) byte.toInt().toChar() else '\uFFFD'
    }
    return chars.concatToString()
}
