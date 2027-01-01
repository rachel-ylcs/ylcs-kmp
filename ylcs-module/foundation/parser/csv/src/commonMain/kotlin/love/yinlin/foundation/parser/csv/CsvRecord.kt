package love.yinlin.foundation.parser.csv

import kotlinx.serialization.Serializable

@Serializable
data class CsvRecord(val fields: List<String>) {
    companion {
        operator fun of(record: String): CsvRecord = CsvRecord([record])
        operator fun of(vararg record: String): CsvRecord = CsvRecord(record.toList())
    }

    init {
        require(fields.isNotEmpty()) { "CSV record must contain at least one field" }
    }

    val size: Int get() = fields.size

    operator fun get(index: Int): String = fields[index]
}
