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
    }

    private val texts = ["rachel-benchmark-payload", "rachel-benchmark-中文!"]
    private val encodedTexts = texts.map { it.encodeToByteArray() }
    private val textWidth = encodedTexts.first().size
    private val intInput = ByteArrayIO(MAX_COUNT * Int.SIZE_BYTES)
    private val intOutput = ByteArrayIO(MAX_COUNT * Int.SIZE_BYTES)
    private val longInput = ByteArrayIO(MAX_COUNT * Long.SIZE_BYTES)
    private val longOutput = ByteArrayIO(MAX_COUNT * Long.SIZE_BYTES)
    private val stringInput = ByteArrayIO(MAX_COUNT * textWidth)
    private val stringOutput = ByteArrayIO(MAX_COUNT * textWidth)
    private var writeSeed = 0

    @Setup
    open fun prepare() {
        check(encodedTexts.all { it.size == textWidth })
        for (index in 0 ..< MAX_COUNT) {
            intInput.writeInt(index * Int.SIZE_BYTES, index * 0x1F123BB5)
            longInput.writeLong(index * Long.SIZE_BYTES, index.toLong() * 0x1F123BB5L)
            stringInput.writeByteArray(index * textWidth, encodedTexts[index and 1])
        }
    }

    @Benchmark
    open fun writeInts(): ByteArray {
        val seed = ++writeSeed
        for (index in 0 ..< count) intOutput.writeInt(index * Int.SIZE_BYTES, seed + index)
        return intOutput.bytes
    }

    @Benchmark
    open fun readInts(): Int {
        var sum = 0
        for (index in 0 ..< count) sum += intInput.readInt(index * Int.SIZE_BYTES)
        return sum
    }

    @Benchmark
    open fun writeStrings(): ByteArray {
        val seed = ++writeSeed
        for (index in 0 ..< count) stringOutput.writeString(index * textWidth, texts[(seed + index) and 1])
        return stringOutput.bytes
    }

    @Benchmark
    open fun writeEncodedStrings(): ByteArray {
        val seed = ++writeSeed
        for (index in 0 ..< count) stringOutput.writeByteArray(index * textWidth, encodedTexts[(seed + index) and 1])
        return stringOutput.bytes
    }

    @Benchmark
    open fun readStrings(): Int {
        var checksum = 0
        for (index in 0 ..< count) {
            val value = stringInput.readString(index * textWidth, textWidth)
            checksum += value.length + value.last().code
        }
        return checksum
    }

    @Benchmark
    open fun writeLongs(): ByteArray {
        val seed = ++writeSeed
        for (index in 0 ..< count) longOutput.writeLong(index * Long.SIZE_BYTES, seed.toLong() + index)
        return longOutput.bytes
    }

    @Benchmark
    open fun readLongs(): Long {
        var sum = 0L
        for (index in 0 ..< count) sum += longInput.readLong(index * Long.SIZE_BYTES)
        return sum
    }

    @Benchmark
    open fun readByteArrays(): Int {
        var checksum = 0
        for (index in 0 ..< count) checksum += stringInput.readByteArray(index * textWidth, textWidth).size
        return checksum
    }
}
