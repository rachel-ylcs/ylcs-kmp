package love.yinlin.compose.image.core

fun ByteArray.matchesImageSignature(offset: Int, signature: String): Boolean {
    if (offset < 0 || offset > size - signature.length) return false
    for (index in signature.indices) {
        if (this[offset + index] != signature[index].code.toByte()) return false
    }
    return true
}
