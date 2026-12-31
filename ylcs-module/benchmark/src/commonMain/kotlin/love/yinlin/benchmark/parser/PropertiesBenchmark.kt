package love.yinlin.benchmark.parser

import kotlinx.benchmark.*
import love.yinlin.foundation.parser.properties.Properties
import love.yinlin.foundation.parser.properties.PropertiesDocument

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class PropertiesBenchmark {
    @Param("100", "1000")
    var rows: Int = 100

    private var source = ""
    private lateinit var bytes: ByteArray
    private lateinit var document: PropertiesDocument

    @Setup
    open fun prepare() {
        source = buildString {
            repeat(rows) { index ->
                if (index % 10 == 0) append("# connection settings\n")
                append("service.$index.endpoint=https://example.test/rpc/$index\n")
                append("service.$index.timeout=1500\n")
                append("service.$index.enabled=true\n")
            }
        }
        document = Properties.parse(source)
        bytes = source.encodeToByteArray()
    }

    @Benchmark
    open fun parse(): PropertiesDocument = Properties.parse(source)

    @Benchmark
    open fun parseLatin1(): PropertiesDocument = Properties.parse(bytes)

    @Benchmark
    open fun encode(): String = Properties.encodeToString(document)
}
