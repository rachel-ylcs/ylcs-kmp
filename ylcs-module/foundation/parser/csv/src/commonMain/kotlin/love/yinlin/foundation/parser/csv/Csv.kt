package love.yinlin.foundation.parser.csv

import org.intellij.lang.annotations.Language

class Csv(val configuration: CsvConfiguration = CsvConfiguration()) {
    fun parse(@Language("CSV") source: String): CsvDocument {
        val content = if (source.startsWith('\uFEFF')) source.substring(1) else source
        val reader = CsvReader(content, configuration)
        val header = if (configuration.hasHeader) reader.read()?.fields else null
        var expectedWidth = header?.size
        val records: MutableList<CsvRecord> = []

        while (true) {
            val record = reader.read() ?: break

            val width = record.size
            if (!configuration.flexible) {
                if (expectedWidth == null) expectedWidth = width
                else if (width != expectedWidth) {
                    throw CsvParseException("Record has $width fields, expected $expectedWidth", reader.recordLine, reader.recordColumn, reader.recordOffset)
                }
            }
            records += record
        }

        return CsvDocument.parsed(header, records)
    }

    fun parse(source: ByteArray): CsvDocument = parse(source.decodeToString())

    fun encodeToString(document: CsvDocument): String = CsvWriter(configuration).write(document)

    companion object {
        val Default: Csv = Csv()

        fun parse(@Language("CSV") source: String): CsvDocument = Default.parse(source)
        fun parse(source: ByteArray): CsvDocument = Default.parse(source)
        fun encodeToString(document: CsvDocument): String = Default.encodeToString(document)
    }
}
