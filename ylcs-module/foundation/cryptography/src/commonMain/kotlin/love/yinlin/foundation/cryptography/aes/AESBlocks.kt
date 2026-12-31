package love.yinlin.foundation.cryptography.aes

internal interface AESBlocks : AutoCloseable {
    fun transform(input: ByteArray, start: Int, count: Int, output: ByteArray, offset: Int)
}
