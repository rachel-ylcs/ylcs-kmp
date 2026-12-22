package love.yinlin.foundation.parser.csv

import kotlinx.serialization.Serializable

@Serializable
data class CsvRecord(val fields: List<String>) {
    init {
        require(fields.isNotEmpty()) { "CSV record must contain at least one field" }
    }

    val size: Int get() = fields.size

    operator fun get(index: Int): String = fields[index]
}
