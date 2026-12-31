package love.yinlin.benchmark.parser

import kotlinx.benchmark.*
import love.yinlin.foundation.parser.xml.Xml
import love.yinlin.foundation.parser.xml.XmlEvent

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class XmlBenchmark {
    @Param("100", "500")
    var elements: Int = 100

    private var source: String = ""
    private var mixedContent: String = ""

    @Setup
    open fun prepare() {
        source = buildString {
            append("<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:x=\"urn:x\" viewBox=\"0 0 100 100\">")
            repeat(elements) { index ->
                append("<g id=\"g$index\" transform=\"translate($index 2)\">")
                append("<path d=\"M0 0 L10 10 C 1 2 3 4 5 6 Z\" x:index=\"$index\"/>")
                append("<rect x=\"1\" y=\"2\" width=\"3\" height=\"4\"/>")
                append("</g>")
            }
            append("</svg>")
        }
        mixedContent = buildString {
            append("<log xmlns='urn:log'>")
            repeat(elements) { index ->
                append("<entry timestamp='$index' source='local &amp; remote'>status &lt;ready&gt;\r\n<![CDATA[detail]]><part xmlns='urn:part'>中文&#10;😀</part></entry>")
            }
            append("</log>")
        }
    }

    @Benchmark
    open fun readAllEvents(): Int {
        val reader = Xml.Default.reader(source)
        var count = 0
        while (true) {
            val event = reader.next() ?: break
            count++
        }
        return count
    }

    @Benchmark
    open fun readElementsOnly(): Int {
        val reader = Xml.Default.reader(source)
        var count = 0
        while (true) {
            val event = reader.next() ?: break
            if (event is XmlEvent.StartElement) count++
        }
        return count
    }

    @Benchmark
    open fun readMixedContent(): Int {
        val reader = Xml.Default.reader(mixedContent)
        var length = 0
        while (true) {
            when (val event = reader.next() ?: break) {
                is XmlEvent.Text -> length += event.text.length
                is XmlEvent.CData -> length += event.text.length
                else -> Unit
            }
        }
        return length
    }
}
