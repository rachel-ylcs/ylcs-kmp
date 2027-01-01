package love.yinlin.foundation.cryptography

import love.yinlin.web.browser.fillRandomValues
import org.khronos.webgl.Int8Array
import org.khronos.webgl.toByteArray

actual object SecureEntropy {
    actual fun bytes(size: Int): ByteArray = fillRandomValues(Int8Array(size)).toByteArray()
}
