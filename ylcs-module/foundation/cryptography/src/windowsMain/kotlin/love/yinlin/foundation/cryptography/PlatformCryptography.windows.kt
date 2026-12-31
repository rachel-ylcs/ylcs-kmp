package love.yinlin.foundation.cryptography

import love.yinlin.foundation.cryptography.aes.AES
import love.yinlin.foundation.cryptography.aes.AESBackend
import love.yinlin.foundation.cryptography.aes.PlatformAES
import love.yinlin.foundation.cryptography.aes.WindowsAESBlocks
import love.yinlin.foundation.cryptography.xchacha20.ChaCha20Transform

internal actual object PlatformCryptography {
    actual fun aesBackend(key: ByteArray, padding: AES.Padding): AESBackend? {
        val material = key.copyOf()
        return PlatformAES(padding) { WindowsAESBlocks(material, it) }
    }

    actual fun chacha20Transform(key: ByteArray, nonce: ByteArray): ChaCha20Transform? = null
}
