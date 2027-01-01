package love.yinlin.foundation.parser.csv

import kotlin.contracts.*

@DslMarker
@Target(AnnotationTarget.CLASS, AnnotationTarget.TYPE)
annotation class CsvDsl

@CsvDsl
class CsvBuilder @PublishedApi internal constructor() {
    @PublishedApi
    internal var headerContent: List<String>? = null

    @PublishedApi
    internal val recordContent: MutableList<CsvRecord> = ArrayList()

    fun header(vararg fields: String) {
        require(fields.isNotEmpty()) { "CSV header must not be empty" }
        headerContent = fields.toList()
    }

    fun header(fields: List<String>) {
        headerContent = fields.toList()
    }

    fun row(vararg fields: String) {
        recordContent += CsvRecord(fields.toList())
    }

    fun row(fields: List<String>) {
        recordContent += CsvRecord(fields.toList())
    }
}

@OptIn(ExperimentalContracts::class)
inline fun buildCsvDocument(block: CsvBuilder.() -> Unit): CsvDocument {
    contract {
        callsInPlace(block, InvocationKind.EXACTLY_ONCE)
    }

    val builder = CsvBuilder()
    builder.block()
    return CsvDocument(builder.headerContent, builder.recordContent)
}

inline fun csv(block: CsvBuilder.() -> Unit): CsvDocument = buildCsvDocument(block)
