package love.yinlin.benchmark.compose

import kotlinx.benchmark.*
import love.yinlin.compose.ui.widget.LogOutputState

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class LogOutputBenchmark {
    @Param("16", "128")
    var lineCount: Int = 16

    private lateinit var lines: List<String>
    private lateinit var plainBatch: String
    private lateinit var ansiBatch: String
    private lateinit var single: LogOutputState
    private lateinit var plain: LogOutputState
    private lateinit var ansi: LogOutputState

    @Setup
    open fun prepare() {
        lines = List(lineCount) { "worker-$it finished reading 4096 bytes" }
        plainBatch = lines.joinToString("\n")
        ansiBatch = lines.joinToString("\n") { "\u001b[38;5;33m$it\u001b[0m" }
        single = fullBuffer()
        plain = fullBuffer()
        ansi = fullBuffer()
    }

    private fun fullBuffer(): LogOutputState = LogOutputState(capacity = 1024).apply {
        append(List(capacity) { "previous line $it" }.joinToString("\n"))
    }

    @Benchmark
    open fun appendPlainLinesIndividually(): Long {
        for (line in lines) single.append(line)
        return single.discarded
    }

    @Benchmark
    open fun appendPlainBatch(): Long {
        plain.append(plainBatch)
        return plain.discarded
    }

    @Benchmark
    open fun appendStyledBatch(): Long {
        ansi.append(ansiBatch)
        return ansi.discarded
    }
}
