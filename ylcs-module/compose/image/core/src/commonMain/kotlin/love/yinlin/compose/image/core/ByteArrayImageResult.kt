package love.yinlin.compose.image.core

class ByteArrayImageResult(private val bytes: ByteArray) : ImageInputResult {
    override val byteCount: Long get() = bytes.size.toLong()
    override suspend fun readByteArray(): ByteArray = bytes
}
