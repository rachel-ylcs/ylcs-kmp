package love.yinlin.foundation.cryptography.aes

import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher as JceCipher
import javax.crypto.spec.SecretKeySpec

internal actual fun platformAes(key: ByteArray, padding: AES.Padding): AesBackend? {
    val spec = SecretKeySpec(key, "AES")
    val encryption = AtomicReference<JceCipher>()
    val decryption = AtomicReference<JceCipher>()
    return PlatformAes(padding) { encrypt ->
        val spare = if (encrypt) encryption else decryption
        val cipher = spare.getAndSet(null) ?: JceCipher.getInstance("AES/ECB/NoPadding").apply {
            init(if (encrypt) JceCipher.ENCRYPT_MODE else JceCipher.DECRYPT_MODE, spec)
        }
        JvmAesBlocks(cipher, spare)
    }
}

private class JvmAesBlocks(private val cipher: JceCipher, private val spare: AtomicReference<JceCipher>) : AesBlocks {
    private var valid = true

    override fun transform(input: ByteArray, start: Int, count: Int, output: ByteArray, offset: Int) {
        try {
            check(cipher.update(input, start, count, output, offset) == count)
        }
        catch (failure: Throwable) {
            valid = false
            throw failure
        }
    }

    override fun close() {
        if (valid && cipher.doFinal().isEmpty()) spare.compareAndSet(null, cipher)
    }
}
