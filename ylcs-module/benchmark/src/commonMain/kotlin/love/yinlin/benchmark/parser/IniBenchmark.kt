package love.yinlin.benchmark.parser

import kotlinx.benchmark.*
import love.yinlin.foundation.parser.ini.Ini
import love.yinlin.foundation.parser.ini.IniDocument

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class IniBenchmark {
    @Param("100", "1000")
    var rows: Int = 100

    private var source = ""
    private var largeSection = ""
    private lateinit var document: IniDocument

    @Setup
    open fun prepare() {
        source = buildString {
            append("version=1\n")
            repeat(rows) { index ->
                append("[service.$index]\n")
                append("endpoint=https://example.test/rpc/$index\n")
                append("timeout=1500\n")
                append("enabled=true\n")
            }
        }
        document = Ini.parse(source)
        largeSection = buildString {
            append("[service]\n")
            repeat(rows) { append("endpoint.$it=https://example.test/rpc/$it\n") }
        }
    }

    @Benchmark
    open fun parse(): IniDocument = Ini.parse(source)

    @Benchmark
    open fun parseLargeSection(): IniDocument = Ini.parse(largeSection)

    @Benchmark
    open fun encode(): String = Ini.encodeToString(document)
}
