package love.yinlin.benchmark.text

import kotlinx.benchmark.*
import love.yinlin.foundation.text.diff.Diff

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class DiffBenchmark {
    @Param("100", "500")
    var lines: Int = 100

    private var oldText: String = ""
    private var newText: String = ""
    private var changedText: String = ""

    @Setup
    open fun prepare() {
        oldText = List(lines) { index -> "line $index value ${index % 13}" }.joinToString("\n")
        newText = List(lines) { index -> if (index % 7 == 0) "changed $index value ${index % 11}" else "line $index value ${index % 13}" }.joinToString("\n")
        changedText = buildString {
            repeat(lines) { index ->
                if (index % 10 == 0) append("inserted value $index\n")
                append("line $index value ${index % 13}\n")
            }
        }
    }

    @Benchmark
    open fun compareChanges(): Int = Diff.compare(oldText, newText).blocks.size

    @Benchmark
    open fun compareIdentical(): Int = Diff.compare(oldText, oldText).blocks.size

    @Benchmark
    open fun compareInsertions(): Int = Diff.compare(oldText, changedText).blocks.size

    @Benchmark
    open fun characterDiff(): Int = Diff.characterDiff(oldText, newText).chunks.size
}
