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
        val entry = Entry(value, nextSequence++)
        entries.add(entry)
        siftUp(entries.lastIndex, entry)
    }

    fun peek(): T? = if (entries.isEmpty()) null else entries[0].value

    fun dequeue(): T? {
        if (entries.isEmpty()) return null
        val top = entries[0].value
        val last = entries.removeAt(entries.lastIndex)
        if (entries.isNotEmpty()) siftDown(0, last)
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

    private fun siftUp(start: Int, entry: Entry<T>) {
        var index = start
        try {
            while (index > 0) {
                val parent = (index - 1) ushr 1
                val parentEntry = entries[parent]
                if (!higherPriority(entry, parentEntry)) break
                entries[index] = parentEntry
                index = parent
            }
        }
        finally {
            entries[index] = entry
        }
    }

    private fun siftDown(start: Int, entry: Entry<T>) {
        var index = start
        val size = entries.size
        val firstLeaf = size ushr 1
        try {
            while (index < firstLeaf) {
                var child = index * 2 + 1
                var childEntry = entries[child]
                val right = child + 1
                if (right < size) {
                    val rightEntry = entries[right]
                    if (higherPriority(rightEntry, childEntry)) {
                        child = right
                        childEntry = rightEntry
                    }
                }
                if (!higherPriority(childEntry, entry)) break
                entries[index] = childEntry
                index = child
            }
        }
        finally {
            entries[index] = entry
        }
    }

    private class Entry<T>(val value: T, val sequence: Long)

    companion {
        fun <T> priorityQueueOf(comparator: Comparator<T>, vararg values: T): PriorityQueue<T> = heapOf(comparator, values)

        private fun <T> heapOf(comparator: Comparator<T>, values: Array<out T>): PriorityQueue<T> {
            val queue = PriorityQueue(comparator, values.size)
            for (value in values) queue.entries.add(Entry(value, queue.nextSequence++))
            for (index in (values.size ushr 1) - 1 downTo 0) queue.siftDown(index, queue.entries[index])
            return queue
        }

        fun <T : Comparable<T>> priorityQueueOf(vararg values: T): PriorityQueue<T> =
            heapOf(Comparator { left, right -> left.compareTo(right) }, values)

        fun <T : Comparable<T>> maxPriorityQueueOf(vararg values: T): PriorityQueue<T> =
            heapOf(Comparator { left, right -> right.compareTo(left) }, values)
    }
}
