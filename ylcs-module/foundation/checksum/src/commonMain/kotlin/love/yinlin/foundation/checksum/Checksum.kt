package love.yinlin.foundation.checksum

abstract class Checksum<T : Any> {
    abstract val value: T

    abstract fun update(data: ByteArray, start: Int, end: Int): Checksum<T>

    abstract fun reset(): T

    fun calculate(data: ByteArray, start: Int = 0, end: Int = data.size): T {
        reset()
        update(data, start, end)
        return value
    }
}
