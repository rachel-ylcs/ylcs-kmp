package love.yinlin.foundation.cryptography.aes

import love.yinlin.concurrent.Atomic
import love.yinlin.exception.throwClean
import javax.crypto.Cipher as JceCipher

internal class JvmAESBlocks(private val cipher: JceCipher, private val spare: Atomic<JceCipher?>) : AESBlocks {
    private var valid = true

    override fun transform(input: ByteArray, start: Int, count: Int, output: ByteArray, offset: Int) {
        throwClean({
            check(cipher.update(input, start, count, output, offset) == count)
        }) {
            valid = false
        }
    }

    override fun close() {
        if (valid && cipher.doFinal().isEmpty()) spare.compareAndSet(null, cipher)
    }
}
