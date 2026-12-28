package love.yinlin.compose.image.core

interface ImageInputResult : AutoCloseable {
    val byteCount: Long? get() = null
    /** Encoded bytes may be shared with another decoder or the encoded cache and are read-only. */
    suspend fun readByteArray(): ByteArray? = null
    suspend fun readString(): String? = null
    suspend fun readPrefix(maxBytes: Int): ByteArray? = readByteArray()?.let {
        if (it.size <= maxBytes) it else it.copyOf(maxBytes)
    }
    override fun close() {}
}
