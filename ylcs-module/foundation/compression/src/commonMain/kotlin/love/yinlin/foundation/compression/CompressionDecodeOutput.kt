package love.yinlin.foundation.compression

internal interface CompressionDecodeOutput {
    val size: Int
    fun writeByte(value: Int)
    fun write(data: ByteArray, offset: Int, count: Int)
    fun fill(value: Int, count: Int)
    fun copyMatch(distance: Int, count: Int, historyStart: Int = 0)
    fun startChecksum(update: (ByteArray, Int, Int) -> Unit)
    fun finishChecksum()
}
