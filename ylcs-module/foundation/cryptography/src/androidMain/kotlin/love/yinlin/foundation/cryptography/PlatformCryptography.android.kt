package love.yinlin.foundation.cryptography

import love.yinlin.foundation.cryptography.aes.AES
import love.yinlin.foundation.cryptography.aes.AESBackend
import love.yinlin.foundation.cryptography.xchacha20.ChaCha20Transform

internal actual object PlatformCryptography {
    // android API 35+ 才引入 ChaCha20ParameterSpec
    actual fun aesBackend(key: ByteArray, padding: AES.Padding): AESBackend? = null

    actual fun chacha20Transform(key: ByteArray, nonce: ByteArray): ChaCha20Transform? = null
}
