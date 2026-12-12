package love.yinlin.benchmark.core

import kotlinx.benchmark.*
import love.yinlin.encoding.Encoding
import love.yinlin.encoding.convert

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class EncodingBenchmark {
    @Param("UTF8", "GBK", "UTF16LE", "UTF32BE")
    var encodingName: String = "UTF8"

    private companion object {
        val TEXT: String = "The quick brown fox jumps over the lazy dog 0123456789. ".repeat(64)
    }

    private val encoding: Encoding get() = Encoding.valueOf(encodingName)

    private var encoded: ByteArray = ByteArray(0)

    @Setup
    open fun prepare() {
        encoded = TEXT.convert(encoding)
    }

    @Benchmark
    open fun encode(): Int = TEXT.convert(encoding).size

    @Benchmark
    open fun decode(): Int = encoded.convert(encoding).length
}
