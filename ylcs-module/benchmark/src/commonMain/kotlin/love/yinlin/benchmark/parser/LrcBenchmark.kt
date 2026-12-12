package love.yinlin.benchmark.parser

import kotlinx.benchmark.*
import love.yinlin.foundation.parser.lrc.Lrc

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class LrcBenchmark {
    private companion object {
        val SOURCE: String = buildString {
            appendLine("[ti:Benchmark]")
            appendLine("[ar:Rachel]")
            appendLine("[al:Ylcs]")
            appendLine("[by:maintainer]")
            repeat(128) { index ->
                val minutes = index / 60
                val seconds = (index % 60).toString().padStart(2, '0')
                appendLine("[$minutes:$seconds.00]Line $index of the lyric payload")
            }
        }
    }

    @Benchmark
    open fun parse(): Int = Lrc.parse(SOURCE).lines.size
}
