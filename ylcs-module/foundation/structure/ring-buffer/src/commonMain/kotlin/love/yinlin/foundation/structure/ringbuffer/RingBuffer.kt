package love.yinlin.foundation.structure.ringbuffer

/**
 * Keeps the newest [capacity] values, with index zero at the oldest retained value.
 * Appending to a full buffer overwrites its oldest value. Instances are not thread-safe.
 */
class RingBuffer<T>(val capacity: Int) : AbstractList<T>(), RandomAccess {
    private val elements: Array<Any?>
    private var next = 0
    override var size = 0
        private set

    init {
        require(capacity >= 0) { "capacity must be non-negative" }
        elements = arrayOfNulls(capacity)
    }

    override fun get(index: Int): T {
        if (index !in 0 ..< size) throw IndexOutOfBoundsException("index: $index, size: $size")
        @Suppress("UNCHECKED_CAST")
        return elements[if (size == capacity) wrappedIndex(index) else index] as T
    }

    fun append(value: T) {
        if (capacity == 0) return
        elements[next] = value
        next++
        if (next == capacity) next = 0
        if (size < capacity) size++
    }

    fun appendAll(values: Iterable<T>) {
        if (capacity == 0) return
        if (values is RingBuffer<*>) {
            if (values !== this || size < capacity) appendBuffer(values)
            return
        }
        for (value in values) append(value)
    }

    private fun appendBuffer(source: RingBuffer<*>) {
        val count = minOf(source.size, capacity)
        if (count == 0) return
        // A partial self-append first copies into free slots, then uses an overlapping copy at the head.
        val sourceElements = source.elements
        val sourceIndex = source.size - count
        var from = if (source.size == source.capacity) source.wrappedIndex(sourceIndex) else sourceIndex
        var remaining = count
        while (remaining > 0) {
            val chunk = minOf(remaining, sourceElements.size - from, capacity - next)
            sourceElements.copyInto(elements, next, from, from + chunk)
            from += chunk
            next += chunk
            if (from == sourceElements.size) from = 0
            if (next == capacity) next = 0
            remaining -= chunk
        }
        size += minOf(count, capacity - size)
    }

    fun clear() {
        elements.fill(null, toIndex = size)
        next = 0
        size = 0
    }

    private fun wrappedIndex(index: Int): Int {
        val tail = capacity - next
        return if (index < tail) next + index else index - tail
    }
}
