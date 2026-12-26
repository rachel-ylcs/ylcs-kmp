package love.yinlin.benchmark.structure

import kotlinx.benchmark.*
import love.yinlin.foundation.structure.ringbuffer.RingBuffer

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class RingBufferBenchmark {
    @Param("256", "4096")
    var capacity: Int = 256

    @Benchmark
    open fun wrapAndRead(): Int {
        val buffer = RingBuffer<Int>(capacity)
        var checksum = 0
        for (value in 0 ..< capacity * 8) {
            buffer.append(value)
            checksum += buffer[0]
        }
        return checksum
    }

    @Benchmark
    open fun dequeBaseline(): Int {
        val deque = ArrayDeque<Int>(capacity)
        var checksum = 0
        for (value in 0 ..< capacity * 8) {
            if (deque.size == capacity) deque.removeFirst()
            deque.addLast(value)
            checksum += deque[0]
        }
        return checksum
    }
}
