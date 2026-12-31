package love.yinlin.foundation.cryptography

import love.yinlin.concurrent.atomic
import love.yinlin.exception.catchingNull
import love.yinlin.foundation.cryptography.aes.AES
import love.yinlin.foundation.cryptography.aes.AESBackend
import love.yinlin.foundation.cryptography.aes.JvmAESBlocks
import love.yinlin.foundation.cryptography.aes.PlatformAES
import love.yinlin.foundation.cryptography.xchacha20.ChaCha20Transform
import javax.crypto.spec.ChaCha20ParameterSpec
import javax.crypto.Cipher as JceCipher
import javax.crypto.spec.SecretKeySpec

@Suppress("GetInstance")
internal actual object PlatformCryptography {
    actual fun aesBackend(key: ByteArray, padding: AES.Padding): AESBackend? {
        val spec = SecretKeySpec(key, "AES")
        val encryption = atomic<JceCipher?>(null)
        val decryption = atomic<JceCipher?>(null)

        return PlatformAES(padding) { encrypt ->
            val spare = if (encrypt) encryption else decryption
            val cipher = spare.exchange(null) ?: JceCipher.getInstance("AES/ECB/NoPadding").apply {
                init(if (encrypt) JceCipher.ENCRYPT_MODE else JceCipher.DECRYPT_MODE, spec)
            }
            JvmAESBlocks(cipher, spare)
        }
    }

    actual fun chacha20Transform(key: ByteArray, nonce: ByteArray): ChaCha20Transform? {
        val cipher = catchingNull { JceCipher.getInstance("ChaCha20") } ?: return null

        cipher.init(JceCipher.ENCRYPT_MODE, SecretKeySpec(key, "ChaCha20"), ChaCha20ParameterSpec(nonce, 0))

        return object : ChaCha20Transform {
            override fun apply(input: ByteArray, start: Int, count: Int, output: ByteArray, offset: Int) {
                check(cipher.update(input, start, count, output, offset) == count)
            }
        }
    }
}
