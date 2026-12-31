package love.yinlin.foundation.cryptography

import kotlinx.cinterop.ExperimentalForeignApi
import love.yinlin.foundation.cryptography.aes.AES
import love.yinlin.foundation.cryptography.aes.AESBackend
import love.yinlin.foundation.cryptography.aes.PlatformAES
import love.yinlin.foundation.cryptography.xchacha20.ChaCha20Transform

@OptIn(ExperimentalForeignApi::class)
internal actual object PlatformCryptography {
    actual fun aesBackend(key: ByteArray, padding: AES.Padding): AESBackend? {
        val evp = LinuxEvp.system ?: return null
        val cipher = evp.aes(key.size) ?: return null
        val material = key.copyOf()
        return PlatformAES(padding) { encrypt -> evp.open(cipher, material, encrypt) }
    }

    actual fun chacha20Transform(key: ByteArray, nonce: ByteArray): ChaCha20Transform? {
        val evp = LinuxEvp.system ?: return null
        val cipher = evp.chaCha20 ?: return null

        val iv = ByteArray(16)
        nonce.copyInto(iv, 4)
        return evp.open(cipher, key, encrypt = true, iv = iv)
    }
}
