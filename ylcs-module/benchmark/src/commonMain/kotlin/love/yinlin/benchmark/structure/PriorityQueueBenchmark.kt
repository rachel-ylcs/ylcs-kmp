package love.yinlin.benchmark.structure

import kotlinx.benchmark.*
import love.yinlin.foundation.structure.priorityqueue.PriorityQueue

@State(Scope.Benchmark)
open class PriorityQueueBenchmark {
    @Param("1000", "10000")
    var count: Int = 1000

    private var values: IntArray = IntArray(0)
    private lateinit var descending: Array<Int>

    @Setup
    open fun prepare() {
        values = IntArray(count) { index -> (index * 2654435761L % 1_000_003L).toInt() }
        descending = Array(count) { count - it }
    }

    @Benchmark
    open fun enqueueOnly(): Int {
        val queue = PriorityQueue.priorityQueueOf<Int>()
        for (value in values) queue.enqueue(value)
        return queue.size
    }

    @Benchmark
    open fun enqueueAndDrain(): Int {
        val queue = PriorityQueue.priorityQueueOf<Int>()
        for (value in values) queue.enqueue(value)
        var checksum = 0
        while (queue.isNotEmpty) checksum = checksum * 31 + queue.dequeue()!!
        return checksum
    }

    @Benchmark
    open fun batchedEnqueueDequeue(): Int {
        val queue = PriorityQueue.priorityQueueOf<Int>()
        var checksum = 0
        var index = 0
        while (index < values.size) {
            queue.enqueue(values[index])
            if (index % 3 == 0) checksum += queue.dequeue()!!
            index++
        }
        while (queue.isNotEmpty) checksum += queue.dequeue()!!
        return checksum
    }

    @Benchmark
    open fun buildDescendingBatch(): Int {
        val queue = PriorityQueue.priorityQueueOf(*descending)
        return queue.size + queue.peek()!!
    }
}
