package love.yinlin.foundation.cryptography.xchacha20

internal interface ChaCha20Transform : AutoCloseable {
    fun apply(input: ByteArray, start: Int, count: Int, output: ByteArray, offset: Int)

    override fun close() {}
}

internal expect fun platformChaCha20(key: ByteArray, nonce: ByteArray): ChaCha20Transform?
