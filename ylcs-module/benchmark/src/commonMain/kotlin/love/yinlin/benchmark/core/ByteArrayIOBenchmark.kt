package love.yinlin.benchmark.core

import kotlinx.benchmark.*
import love.yinlin.io.ByteArrayIO

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class ByteArrayIOBenchmark {
    @Param("64", "1024")
    var count: Int = 0

    private companion object {
        const val MAX_COUNT = 1024
        const val TEXT = "rachel-benchmark-payload"
    }

    private val intBytes = ByteArray(MAX_COUNT * Int.SIZE_BYTES)
    private val stringBytes = ByteArray(MAX_COUNT * TEXT.length)

    @Setup
    open fun prepare() {
        val io = ByteArrayIO(intBytes)
        for (index in 0 ..< MAX_COUNT) io.writeInt(index * Int.SIZE_BYTES, index)
    }

    @Benchmark
    open fun writeInts(): Int {
        val io = ByteArrayIO(intBytes)
        for (index in 0 ..< count) io.writeInt(index * Int.SIZE_BYTES, index)
        return io.readInt(0)
    }

    @Benchmark
    open fun readInts(): Int {
        val io = ByteArrayIO(intBytes)
        var sum = 0
        for (index in 0 ..< count) sum += io.readInt(index * Int.SIZE_BYTES)
        return sum
    }

    @Benchmark
    open fun writeStrings(): Int {
        val io = ByteArrayIO(stringBytes)
        for (index in 0 ..< count) io.writeString(index * TEXT.length, TEXT)
        return io.readInt(0)
    }

    @Benchmark
    open fun readStrings(): Int {
        val io = ByteArrayIO(stringBytes)
        var length = 0
        for (index in 0 ..< count) length += io.readString(index * TEXT.length, TEXT.length).length
        return length
    }
}
