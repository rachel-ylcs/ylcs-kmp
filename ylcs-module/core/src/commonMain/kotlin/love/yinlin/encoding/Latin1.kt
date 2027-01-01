package love.yinlin.encoding

internal fun convertStringToLatin1(data: String): ByteArray {
    val bytes = ByteArray(data.length)
    var input = 0
    var output = 0
    while (input < data.length) {
        val char = data[input++]
        val code = char.code
        if (code <= 0xFF) bytes[output++] = code.toByte()
        else {
            if (char.isHighSurrogate() && input < data.length && data[input].isLowSurrogate()) input++
            bytes[output++] = 0x3F
        }
    }
    return if (output == bytes.size) bytes else bytes.copyOf(output)
}

internal fun convertLatin1ToString(data: ByteArray): String {
    val chars = CharArray(data.size) { index ->
        data[index].toUByte().toInt().toChar()
    }
    return chars.concatToString()
}
