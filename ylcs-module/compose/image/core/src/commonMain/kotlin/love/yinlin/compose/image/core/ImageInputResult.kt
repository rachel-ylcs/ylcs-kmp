package love.yinlin.compose.image.core

interface ImageInputResult : AutoCloseable {
    val byteCount: Long? get() = null
    suspend fun readByteArray(): ByteArray? = null
    suspend fun readString(): String? = null
    suspend fun readPrefix(maxBytes: Int): ByteArray? = readByteArray()?.let {
        if (it.size <= maxBytes) it else it.copyOf(maxBytes)
    }
    override fun close() {}
}
