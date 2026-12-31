package love.yinlin.benchmark.structure

import kotlinx.benchmark.*
import love.yinlin.foundation.structure.ringbuffer.RingBuffer

@State(Scope.Benchmark)
open class RingBufferBenchmark {
    @Param("256", "4096")
    var capacity: Int = 256

    private lateinit var source: RingBuffer<Int>

    @Setup
    open fun prepare() {
        source = RingBuffer(capacity)
        source.appendAll(0 ..< capacity + capacity / 3)
    }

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

    @Benchmark
    open fun appendWrappedBuffer(): Int {
        val buffer = RingBuffer<Int>(capacity)
        buffer.append(-1)
        buffer.appendAll(source)
        return buffer[0] + buffer[capacity - 1]
    }
}
