package love.yinlin.foundation.structure.ringbuffer

/**
 * Keeps the newest [capacity] values, with index zero at the oldest retained value.
 * Appending to a full buffer overwrites its oldest value. Instances are not thread-safe.
 */
class RingBuffer<T>(val capacity: Int) : AbstractList<T>() {
    private val elements: Array<Any?>
    private var start = 0
    override var size = 0
        private set

    init {
        require(capacity >= 0) { "capacity must be non-negative" }
        elements = arrayOfNulls(capacity)
    }

    override fun get(index: Int): T {
        if (index !in 0 ..< size) throw IndexOutOfBoundsException("index: $index, size: $size")
        @Suppress("UNCHECKED_CAST")
        return elements[physicalIndex(index)] as T
    }

    fun append(value: T) {
        if (capacity == 0) return
        if (size == capacity) {
            elements[start] = value
            start++
            if (start == capacity) start = 0
        }
        else {
            elements[physicalIndex(size)] = value
            size++
        }
    }

    fun appendAll(values: Iterable<T>) {
        if (capacity == 0) return
        val source = if (values === this) toList() else values
        for (value in source) append(value)
    }

    fun clear() {
        if (size <= capacity - start) elements.fill(null, start, start + size)
        else elements.fill(null)
        start = 0
        size = 0
    }

    private fun physicalIndex(index: Int): Int {
        val tail = capacity - start
        return if (index < tail) start + index else index - tail
    }
}
