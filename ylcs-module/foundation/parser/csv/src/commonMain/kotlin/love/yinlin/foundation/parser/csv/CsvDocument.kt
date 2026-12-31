package love.yinlin.foundation.parser.csv

import kotlinx.serialization.Serializable
import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.reflect.metaClassName
import love.yinlin.serialization.StringSerializer

@Serializable(CsvDocument.Serializer::class)
class CsvDocument private constructor(
    private val headerContent: List<String>?,
    private val recordsContent: List<CsvRecord>,
    @Suppress("unused") owned: Unit,
) {
    constructor(header: List<String>?, records: List<CsvRecord>) : this(
        header?.also { require(it.isNotEmpty()) { "CSV header must not be empty" } }?.toList(),
        records.map { CsvRecord(it.fields.toList()) },
        Unit,
    )

    val header: List<String>? get() = headerContent
    val records: List<CsvRecord> get() = recordsContent
    val size: Int get() = recordsContent.size
    val columns: Int? get() = headerContent?.size ?: recordsContent.firstOrNull()?.size

    companion {
        internal fun parsed(header: List<String>?, records: List<CsvRecord>): CsvDocument = CsvDocument(header, records, Unit)
    }

    operator fun get(index: Int): CsvRecord = recordsContent[index]

    @OptIn(CompatibleRachelApi::class)
    object Serializer : StringSerializer<CsvDocument>(metaClassName<CsvDocument>()) {
        override fun encode(value: CsvDocument): String = Csv.encodeToString(value)
        override fun decode(value: String): CsvDocument = Csv.parse(value)
    }

    override fun equals(other: Any?): Boolean = other is CsvDocument && headerContent == other.headerContent && recordsContent == other.recordsContent
    override fun hashCode(): Int = 31 * (headerContent?.hashCode() ?: 0) + recordsContent.hashCode()
}
