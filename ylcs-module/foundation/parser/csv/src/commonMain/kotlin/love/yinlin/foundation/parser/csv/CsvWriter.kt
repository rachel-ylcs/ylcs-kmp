package love.yinlin.foundation.parser.csv

internal class CsvWriter(private val configuration: CsvConfiguration) {
    fun write(document: CsvDocument): String {
        val output = StringBuilder()
        document.header?.let { writeRecord(output, it) }
        for (record in document.records) writeRecord(output, record.fields)
        return output.toString()
    }

    private fun writeRecord(output: StringBuilder, fields: List<String>) {
        val single = fields.size == 1
        for (index in fields.indices) {
            if (index > 0) output.append(configuration.delimiter)
            val field = fields[index]
            if (needsQuote(field, index == 0, single)) {
                output.append(configuration.quote)
                for (c in field) {
                    if (c == configuration.quote) output.append(configuration.quote)
                    output.append(c)
                }
                output.append(configuration.quote)
            }
            else output.append(field)
        }
        output.append(configuration.lineEnding)
    }

    private fun needsQuote(field: String, first: Boolean, single: Boolean): Boolean {
        if (field.isEmpty()) return single
        if (field.indexOf(configuration.delimiter) >= 0) return true
        if (field.indexOf(configuration.quote) >= 0) return true
        if ('\r' in field || '\n' in field) return true
        if (first && configuration.comment != null && field[0] == configuration.comment) return true
        return false
    }
}
