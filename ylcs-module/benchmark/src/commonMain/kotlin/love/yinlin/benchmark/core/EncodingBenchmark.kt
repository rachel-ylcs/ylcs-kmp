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

    @Param("ascii", "cjk")
    var textKind: String = "ascii"

    private companion object {
        val ASCII_TEXT: String = "The quick brown fox jumps over the lazy dog 0123456789. ".repeat(64)
        val CJK_TEXT: String = "夜饮东坡醒复醉，归来仿佛三更。家童鼻息已雷鸣，敲门都不应，倚杖听江声。".repeat(32)
    }

    private val encoding: Encoding get() = Encoding.valueOf(encodingName)

    private var text: String = ""
    private var encoded: ByteArray = ByteArray(0)

    @Setup
    open fun prepare() {
        text = if (textKind == "cjk") CJK_TEXT else ASCII_TEXT
        encoded = text.convert(encoding)
    }

    @Benchmark
    open fun encode(): Int = text.convert(encoding).size

    @Benchmark
    open fun decode(): Int = encoded.convert(encoding).length
}
