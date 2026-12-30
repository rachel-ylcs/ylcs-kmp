package love.yinlin.foundation.compression

import kotlinx.io.Sink
import love.yinlin.io.IncrementalSession

interface IncrementalCompressionCodec : CompressionCodec {
    /** 输出由调用方管理，会话结束时不关闭或刷新 [output] */
    fun newCompressor(output: Sink): IncrementalSession<ByteArray, Unit>

    /**
     * 数据可能在流尾校验完成前写出，调用方需要等待 finish 成功
     *
     * 解压上限覆盖整次会话，包括串联成员
     */
    fun newDecompressor(output: Sink): IncrementalSession<ByteArray, Unit>
}
