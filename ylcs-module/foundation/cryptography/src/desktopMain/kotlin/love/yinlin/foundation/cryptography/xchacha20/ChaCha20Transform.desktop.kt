package love.yinlin.foundation.cryptography.xchacha20

import java.security.NoSuchAlgorithmException
import javax.crypto.Cipher as JceCipher
import javax.crypto.spec.ChaCha20ParameterSpec
import javax.crypto.spec.SecretKeySpec

internal actual fun platformChaCha20(key: ByteArray, nonce: ByteArray): ChaCha20Transform? {
    val cipher = try {
        JceCipher.getInstance("ChaCha20")
    }
    catch (_: NoSuchAlgorithmException) { return null }
    cipher.init(JceCipher.ENCRYPT_MODE, SecretKeySpec(key, "ChaCha20"), ChaCha20ParameterSpec(nonce, 0))
    return object : ChaCha20Transform {
        override fun apply(input: ByteArray, start: Int, count: Int, output: ByteArray, offset: Int) {
            check(cipher.update(input, start, count, output, offset) == count)
        }
    }
}
