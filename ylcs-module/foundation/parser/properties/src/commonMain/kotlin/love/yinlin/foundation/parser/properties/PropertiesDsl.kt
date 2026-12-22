package love.yinlin.foundation.parser.properties

import kotlin.contracts.*

@DslMarker
@Target(AnnotationTarget.CLASS, AnnotationTarget.TYPE)
annotation class PropertiesDsl

@PropertiesDsl
class PropertiesBuilder @PublishedApi internal constructor() {
    @PublishedApi
    internal val content: LinkedHashMap<String, String> = linkedMapOf()

    infix fun String.with(value: String) { content[this] = value }
    infix fun String.with(value: Number) { content[this] = value.toString() }
    infix fun String.with(value: Boolean) { content[this] = value.toString() }

    fun merge(value: Map<String, String>) { content.putAll(value) }
}

@OptIn(ExperimentalContracts::class)
inline fun buildProperties(block: PropertiesBuilder.() -> Unit): PropertiesDocument {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val builder = PropertiesBuilder()
    builder.block()
    return PropertiesDocument(builder.content)
}

inline fun properties(block: PropertiesBuilder.() -> Unit): PropertiesDocument = buildProperties(block)
