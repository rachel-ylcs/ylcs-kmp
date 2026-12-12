package love.yinlin.benchmark.parser

import kotlinx.benchmark.*
import love.yinlin.foundation.parser.toml.Toml

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class TomlBenchmark {
    private companion object {
        val SOURCE: String = buildString {
            repeat(64) { index ->
                appendLine("[section$index]")
                appendLine("name = \"value$index\"")
                appendLine("count = $index")
                appendLine("enabled = true")
                appendLine("ratio = 1.5")
                appendLine("tags = [\"alpha\", \"beta\", \"gamma\"]")
                appendLine()
            }
        }
    }

    private val document = Toml.parse(SOURCE)

    @Benchmark
    open fun parse(): Int = Toml.parse(SOURCE).root.size

    @Benchmark
    open fun encode(): Int = Toml.encodeToString(document).length
}
