package love.yinlin.benchmark.parser

import kotlinx.benchmark.*
import love.yinlin.foundation.parser.arguments.Arguments

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class ArgumentsBenchmark {
    private companion object {
        const val COMMAND_LINE = "app.exe --input=input.txt --output=output.txt --level=3 --workers=8 --verbose --timeout=1500 --label=\"benchmark payload\" --mode=strict"

        val ARGS: Array<out String> = [
            "app.exe",
            "--input=input.txt",
            "--output=output.txt",
            "--level=3",
            "--workers=8",
            "--verbose",
            "--timeout=1500",
            "--label=\"benchmark payload\"",
            "--mode=strict",
        ]
    }

    @Benchmark
    open fun parseCommandLine(): Int = Arguments(COMMAND_LINE).size

    @Benchmark
    open fun parseArray(): Int = Arguments(ARGS).size
}
