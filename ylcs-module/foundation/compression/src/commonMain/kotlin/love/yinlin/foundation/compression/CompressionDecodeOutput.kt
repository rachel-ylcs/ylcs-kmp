package love.yinlin.foundation.compression

internal interface CompressionDecodeOutput : CompressionWriter {
    val size: Int
    fun fill(value: Int, count: Int)
    fun copyMatch(distance: Int, count: Int, historyStart: Int = 0)
    fun startChecksum(update: (ByteArray, Int, Int) -> Unit)
    fun finishChecksum()
}
