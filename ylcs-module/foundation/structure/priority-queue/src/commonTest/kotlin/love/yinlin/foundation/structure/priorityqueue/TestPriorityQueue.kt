package love.yinlin.foundation.structure.priorityqueue

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestPriorityQueue {
    private data class Task(val name: String, val priority: Int)

    @Test
    fun dequeuesInPriorityOrder() {
        val queue = PriorityQueue.priorityQueueOf(5, 1, 9, 3, 7)
        assertEquals(5, queue.size)
        assertEquals(1, queue.peek())
        val drained = ArrayList<Int>()
        while (queue.isNotEmpty) drained += queue.dequeue()!!
        assertEquals([1, 3, 5, 7, 9], drained)
        assertTrue(queue.isEmpty)
        assertNull(queue.peek())
        assertNull(queue.dequeue())
    }

    @Test
    fun supportsMaxHeapAndCustomComparator() {
        val max = PriorityQueue.maxPriorityQueueOf(5, 1, 9, 3, 7)
        assertEquals([9, 7, 5, 3, 1], List(5) { max.dequeue()!! })

        val byLength = PriorityQueue.priorityQueueOf(
            Comparator<Task> { left, right -> left.priority.compareTo(right.priority) },
            Task("medium", 2),
            Task("low", 1),
            Task("high", 3),
        )
        assertEquals(["low", "medium", "high"], List(3) { byLength.dequeue()!!.name })
    }

    @Test
    fun equalPrioritiesKeepFifoInsertionOrder() {
        val comparison = Comparator<Task> { left, right -> left.priority.compareTo(right.priority) }
        val queue = PriorityQueue(comparison)
        val names = ["a", "b", "c", "d", "e", "f", "g"]
        for (name in names) queue.enqueue(Task(name, 1))
        queue.enqueue(Task("urgent", 0))
        assertEquals("urgent", queue.dequeue()!!.name)
        assertEquals(names, List(names.size) { queue.dequeue()!!.name })

        val interleaved = PriorityQueue(comparison)
        interleaved.enqueue(Task("first", 2))
        interleaved.enqueue(Task("high", 1))
        interleaved.enqueue(Task("second", 2))
        interleaved.dequeue()
        interleaved.enqueue(Task("third", 2))
        assertEquals(["first", "second", "third"], List(3) { interleaved.dequeue()!!.name })
    }

    @Test
    fun dynamicGrowthAndClearResetState() {
        val queue = PriorityQueue<Int>(Comparator { left, right -> left.compareTo(right) }, 2)
        val values = (0 ..< 200).map { (it * 37) % 101 }
        for (value in values) queue.enqueue(value)
        assertEquals(values.size, queue.size)
        val expected = values.sorted()
        assertEquals(expected, List(values.size) { queue.dequeue()!! })

        queue.enqueue(3)
        queue.enqueue(1)
        queue.enqueue(2)
        queue.clear()
        assertTrue(queue.isEmpty)
        assertEquals(0, queue.size)
        queue.enqueue(4)
        queue.enqueue(2)
        assertEquals([2, 4], List(2) { queue.dequeue()!! })
    }

    @Test
    fun handlesDuplicatesAndNegativeValues() {
        val queue = PriorityQueue.priorityQueueOf(-1, 4, -1, 0, 4, -5)
        assertEquals([-5, -1, -1, 0, 4, 4], List(6) { queue.dequeue()!! })
    }

    @Test
    fun rejectsNegativeInitialCapacity() {
        assertFailsWith<IllegalArgumentException> { PriorityQueue<Int>(Comparator { left, right -> left.compareTo(right) }, -1) }
    }

    @Test
    fun heapifiesLargeBatchesWithStableComparatorTies() {
        val tasks = Array(513) { index -> Task(index.toString(), (512 - index) % 7) }
        val comparator = Comparator<Task> { left, right -> left.priority.compareTo(right.priority) }
        val queue = PriorityQueue.priorityQueueOf(comparator, *tasks)
        val appended = Task("last", 1)
        queue.enqueue(appended)
        val expected = (tasks.asList() + appended).sortedWith(comparator)
        assertEquals(expected, List(expected.size) { queue.dequeue() })
        assertTrue(queue.isEmpty)
    }
}
