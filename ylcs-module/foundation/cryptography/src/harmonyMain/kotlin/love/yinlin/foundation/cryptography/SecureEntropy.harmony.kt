package love.yinlin.foundation.cryptography

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.harmony.posix.arc4random_buf

@OptIn(ExperimentalForeignApi::class)
actual object SecureEntropy {
    actual fun bytes(size: Int): ByteArray {
        val data = ByteArray(size)
        if (data.isNotEmpty()) data.usePinned { arc4random_buf(it.addressOf(0), size.convert()) }
        return data
    }
}
