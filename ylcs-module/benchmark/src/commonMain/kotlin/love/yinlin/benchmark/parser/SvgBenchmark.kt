package love.yinlin.benchmark.parser

import kotlinx.benchmark.*
import love.yinlin.foundation.parser.svg.Svg
import love.yinlin.foundation.parser.svg.SvgDocument

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class SvgBenchmark {
    @Param("50", "200")
    var shapes: Int = 50

    private var source: String = ""
    private var paths: String = ""
    private var document: SvgDocument = SvgDocument()

    @Setup
    open fun prepare() {
        source = buildString {
            append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 1000 1000\" width=\"100%\" height=\"100%\">")
            repeat(shapes) { index ->
                append("<g id=\"g$index\" transform=\"translate($index 2) scale(1.5)\" fill=\"#336699\" stroke=\"black\" stroke-width=\"2\">")
                append("<path d=\"M0 0 L10 10 h5 v5 C 1 2 3 4 5 6 S 7 8 9 10 A 25 25 0 0 1 50 50 Z\"/>")
                append("<rect x=\"1\" y=\"2\" width=\"30\" height=\"40\" rx=\"2\" fill=\"red\"/>")
                append("<circle cx=\"10\" cy=\"10\" r=\"5\" opacity=\"0.5\"/>")
                append("<polyline points=\"0,0 10,10 20,0\"/>")
                append("<text x=\"0\" y=\"10\" font-size=\"12\">label $index<tspan fill=\"red\">!</tspan></text>")
                append("<image href=\"asset.png\" width=\"10\" height=\"10\"/>")
                append("</g>")
            }
            append("</svg>")
        }
        document = Svg.parse(source)
        paths = buildString {
            append("<svg>")
            repeat(shapes) { index ->
                append("<path d='M$index 0.125 c1.33333333333333e-15 2.5 3.25 4.5 5.25 6.5 a4.5 6.25 0 0 1 12.25 9.875z'/>")
            }
            append("</svg>")
        }
    }

    @Benchmark
    open fun parse(): Int = Svg.parse(source).children.size

    @Benchmark
    open fun parsePaths(): SvgDocument = Svg.parse(paths)

    @Benchmark
    open fun encode(): Int = Svg.encodeToString(document).length
}
