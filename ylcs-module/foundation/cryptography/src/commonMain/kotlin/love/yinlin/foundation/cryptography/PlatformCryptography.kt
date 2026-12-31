package love.yinlin.foundation.cryptography

import love.yinlin.foundation.cryptography.aes.AES
import love.yinlin.foundation.cryptography.aes.AESBackend
import love.yinlin.foundation.cryptography.xchacha20.ChaCha20Transform

internal expect object PlatformCryptography {
    fun aesBackend(key: ByteArray, padding: AES.Padding): AESBackend?

    fun chacha20Transform(key: ByteArray, nonce: ByteArray): ChaCha20Transform?
}
