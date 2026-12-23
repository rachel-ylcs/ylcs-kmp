package love.yinlin.foundation.structure.priorityqueue

/**
 * 普通二叉堆优先队列。
 *
 * [comparator] 比较结果较小者先出队；结果相同时保持入队先后顺序。
 */
class PriorityQueue<T>(
    val comparator: Comparator<T>,
    initialCapacity: Int = 0,
) {
    private val entries: ArrayList<Entry<T>>
    private var nextSequence: Long = 0L

    init {
        require(initialCapacity >= 0) { "initialCapacity must not be negative" }
        entries = ArrayList(initialCapacity)
    }

    val size: Int get() = entries.size
    val isEmpty: Boolean get() = entries.isEmpty()
    val isNotEmpty: Boolean get() = entries.isNotEmpty()

    fun enqueue(value: T) {
        entries += Entry(value, nextSequence++)
        siftUp(entries.lastIndex)
    }

    fun peek(): T? = entries.firstOrNull()?.value

    fun dequeue(): T? {
        if (entries.isEmpty()) return null
        val top = entries[0].value
        val last = entries.removeAt(entries.lastIndex)
        if (entries.isNotEmpty()) {
            entries[0] = last
            siftDown(0)
        }
        return top
    }

    fun clear() {
        entries.clear()
        nextSequence = 0L
    }

    private fun higherPriority(left: Entry<T>, right: Entry<T>): Boolean {
        val comparison = comparator.compare(left.value, right.value)
        return if (comparison != 0) comparison < 0 else left.sequence < right.sequence
    }

    private fun swap(first: Int, second: Int) {
        val temporary = entries[first]
        entries[first] = entries[second]
        entries[second] = temporary
    }

    private fun siftUp(start: Int) {
        var index = start
        while (index > 0) {
            val parent = (index - 1) / 2
            if (!higherPriority(entries[index], entries[parent])) break
            swap(index, parent)
            index = parent
        }
    }

    private fun siftDown(start: Int) {
        var index = start
        val size = entries.size
        while (true) {
            val left = index * 2 + 1
            if (left >= size) break
            val right = left + 1
            var candidate = left
            if (right < size && higherPriority(entries[right], entries[left])) candidate = right
            if (!higherPriority(entries[candidate], entries[index])) break
            swap(index, candidate)
            index = candidate
        }
    }

    private class Entry<T>(val value: T, val sequence: Long)

    companion {
        fun <T> priorityQueueOf(comparator: Comparator<T>, vararg values: T): PriorityQueue<T> {
            val queue = PriorityQueue(comparator, values.size)
            for (value in values) queue.enqueue(value)
            return queue
        }

        fun <T : Comparable<T>> priorityQueueOf(vararg values: T): PriorityQueue<T> {
            val queue = PriorityQueue<T>(Comparator { left, right -> left.compareTo(right) }, values.size)
            for (value in values) queue.enqueue(value)
            return queue
        }

        fun <T : Comparable<T>> maxPriorityQueueOf(vararg values: T): PriorityQueue<T> {
            val queue = PriorityQueue<T>(Comparator { left, right -> right.compareTo(left) }, values.size)
            for (value in values) queue.enqueue(value)
            return queue
        }
    }
}
