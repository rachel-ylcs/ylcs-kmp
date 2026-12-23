package love.yinlin.benchmark.core

import kotlinx.benchmark.*
import love.yinlin.foundation.checksum.Adler32
import love.yinlin.foundation.checksum.CRC32

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class ChecksumBenchmark {
    @Param("1024", "65536")
    var size: Int = 1024

    private val data: ByteArray = ByteArray(65536) { ((it * 31) xor (it shr 3)).toByte() }

    @Benchmark
    open fun crc32Bulk(): Int = CRC32().update(data, 0, size).value

    @Benchmark
    open fun crc32Single(): Int {
        val crc = CRC32()
        for (index in 0 ..< size) crc.update(data[index])
        return crc.value
    }

    @Benchmark
    open fun adler32Bulk(): Int = Adler32().update(data, 0, size).value

    @Benchmark
    open fun adler32Single(): Int {
        val adler = Adler32()
        for (index in 0 ..< size) adler.update(data[index])
        return adler.value
    }
}
