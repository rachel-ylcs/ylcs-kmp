package love.yinlin.foundation.parser.csv

internal class CsvWriter(private val configuration: CsvConfiguration) {
    private val delimiter = configuration.delimiter
    private val quote = configuration.quote
    private val comment = configuration.comment

    fun write(document: CsvDocument): String {
        val output = StringBuilder()
        document.header?.let { writeRecord(output, it) }
        for (record in document.records) writeRecord(output, record.fields)
        return output.toString()
    }

    private fun writeRecord(output: StringBuilder, fields: List<String>) {
        val single = fields.size == 1
        for (index in fields.indices) {
            if (index > 0) output.append(delimiter)
            val field = fields[index]
            if (needsQuote(field, index == 0, single)) {
                output.append(quote)
                var start = 0
                var next = field.indexOf(quote)
                while (next >= 0) {
                    output.append(field, start, next + 1).append(quote)
                    start = next + 1
                    next = field.indexOf(quote, start)
                }
                output.append(field, start, field.length).append(quote)
            }
            else output.append(field)
        }
        output.append(configuration.lineEnding)
    }

    private fun needsQuote(field: String, first: Boolean, single: Boolean): Boolean {
        if (field.isEmpty()) return single
        if (first && comment != null && field[0] == comment) return true
        for (index in field.indices) {
            val c = field[index]
            if (c == delimiter || c == quote || c == '\r' || c == '\n') return true
        }
        return false
    }
}
