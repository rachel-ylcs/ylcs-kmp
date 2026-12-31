package love.yinlin.benchmark.parser

import kotlinx.benchmark.*
import love.yinlin.foundation.parser.csv.Csv
import love.yinlin.foundation.parser.csv.CsvDocument
import love.yinlin.foundation.parser.csv.CsvReader

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class CsvBenchmark {
    @Param("100", "1000")
    var rows: Int = 100

    private var source = ""
    private lateinit var document: CsvDocument

    @Setup
    open fun prepare() {
        source = buildString {
            append("id,name,city,status,description\r\n")
            repeat(rows) { index ->
                append("$index,service-$index,深圳,active,")
                if (index % 4 == 0) append("\"has, \"\"quoted\"\" field\"\r\n")
                else append("ordinary field\r\n")
            }
        }
        document = Csv.parse(source)
    }

    @Benchmark
    open fun parse(): CsvDocument = Csv.parse(source)

    @Benchmark
    open fun readRecords(): Int {
        val reader = CsvReader(source)
        var fields = 0
        while (true) {
            val record = reader.read() ?: break
            fields += record.size
        }
        return fields
    }

    @Benchmark
    open fun encode(): String = Csv.encodeToString(document)
}
