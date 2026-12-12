package love.yinlin.benchmark.parser

import kotlinx.benchmark.*
import love.yinlin.foundation.parser.markdown.Markdown

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class MarkdownBenchmark {
    private companion object {
        val SOURCE: String = buildString {
            repeat(48) { index ->
                appendLine("# Section $index")
                appendLine()
                appendLine("The quick **brown** fox *jumps* over the `lazy` dog at line $index.")
                appendLine()
                appendLine("- item one")
                appendLine("- item two")
                appendLine()
                appendLine("> quoted text for section $index")
                appendLine()
            }
        }
    }

    private val document = Markdown.parse(SOURCE)

    @Benchmark
    open fun parse(): Int = Markdown.parse(SOURCE).size

    @Benchmark
    open fun encode(): Int = Markdown.encodeToString(document).length
}
