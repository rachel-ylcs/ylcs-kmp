package love.yinlin.foundation.cryptography.aes

import kotlinx.io.Sink
import love.yinlin.foundation.cryptography.Cipher
import love.yinlin.foundation.cryptography.IncrementalCipher
import love.yinlin.foundation.cryptography.PlatformCryptography
import love.yinlin.foundation.cryptography.SecureEntropy
import love.yinlin.io.IncrementalSession

class AES(
    key: ByteArray,
    val mode: Mode = Mode.ECB,
    val padding: Padding = Padding.PKCS7,
) : Cipher(), IncrementalCipher {
    enum class KeySize(val bytes: Int) {
        B128(16),
        B192(24),
        B256(32)
    }

    enum class Mode { ECB }

    enum class Padding { PKCS7, NONE }

    companion {
        fun generateKey(keySize: KeySize = KeySize.B256): ByteArray = SecureEntropy.bytes(keySize.bytes)
    }

    private val backend: AESBackend

    init {
        require(key.size == 16 || key.size == 24 || key.size == 32) { "AES key must contain 16, 24 or 32 bytes" }
        backend = when (mode) {
            Mode.ECB -> PlatformCryptography.aesBackend(key, padding) ?: KotlinAES(key, padding)
        }
    }

    override fun encode(data: ByteArray): ByteArray = backend.encode(data)

    override fun decode(data: ByteArray): ByteArray = backend.decode(data)

    override fun newEncryptor(output: Sink): IncrementalSession<ByteArray, Unit> = backend.newEncryptor(output)

    override fun newDecryptor(output: Sink): IncrementalSession<ByteArray, Unit> = backend.newDecryptor(output)
}
