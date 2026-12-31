package love.yinlin.foundation.cryptography

import kotlinx.io.Sink
import love.yinlin.io.IncrementalSession

interface IncrementalCipher : Cryptography {
    /** 会话借用 [output]，由调用方刷新和关闭 */
    fun newEncryptor(output: Sink): IncrementalSession<ByteArray, Unit>

    /**
     * 输出可能先于尾部格式检查到达。认证与否取决于具体算法和消息格式
     *
     * 会话借用 [output]，由调用方刷新和关闭
     */
    fun newDecryptor(output: Sink): IncrementalSession<ByteArray, Unit>
}
