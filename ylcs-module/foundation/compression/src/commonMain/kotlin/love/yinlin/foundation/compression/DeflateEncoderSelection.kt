package love.yinlin.foundation.compression

// Keep the portable encoder's low cost for data with few local matches. A sample
// only chooses an encoder: both paths still compress the whole input.
internal fun preferPlatformDeflate(data: ByteArray, start: Int, end: Int): Boolean {
    if (end - start < 2048) return true
    val fingerprints = IntArray(256)
    val sampleEnd = start + 2046
    for (index in start ..< sampleEnd step 7) {
        val first = data[index].toUByte().toInt()
        val second = data[index + 1].toUByte().toInt()
        val third = data[index + 2].toUByte().toInt()
        val fingerprint = ((first shl 16) or (second shl 8) or third) + 1
        val slot = (first * 31 + second * 7 + third) and 255
        if (fingerprints[slot] == fingerprint) return true
        fingerprints[slot] = fingerprint
    }
    return false
}
