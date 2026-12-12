package love.yinlin.benchmark.parser

import kotlinx.benchmark.*
import love.yinlin.foundation.parser.yaml.Yaml
import love.yinlin.foundation.parser.yaml.YamlObject

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class YamlBenchmark {
    private companion object {
        val SOURCE: String = buildString {
            repeat(64) { index ->
                appendLine("section$index:")
                appendLine("  name: value$index")
                appendLine("  count: $index")
                appendLine("  enabled: true")
                appendLine("  ratio: 1.5")
                appendLine("  tags:")
                appendLine("    - alpha")
                appendLine("    - beta")
            }
        }
    }

    private val document = Yaml.parse(SOURCE)

    @Benchmark
    open fun parse(): Int = (Yaml.parse(SOURCE).root as? YamlObject)?.size ?: 0

    @Benchmark
    open fun encode(): Int = Yaml.encodeToString(document).length
}
