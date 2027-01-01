package love.yinlin.foundation.parser.ini

import kotlin.contracts.*

@DslMarker
@Target(AnnotationTarget.CLASS, AnnotationTarget.TYPE)
annotation class IniDsl

@IniDsl
class IniSectionBuilder @PublishedApi internal constructor(
    @PublishedApi internal val content: MutableMap<String, String>,
) {
    infix fun String.with(value: String) { content[this] = value }
    infix fun String.with(value: Number) { content[this] = value.toString() }
    infix fun String.with(value: Boolean) { content[this] = value.toString() }
}

@IniDsl
class IniBuilder @PublishedApi internal constructor() {
    @PublishedApi
    internal val globalContent: LinkedHashMap<String, String> = linkedMapOf()

    @PublishedApi
    internal val sectionOrder: MutableList<String> = []

    @PublishedApi
    internal val sectionContent: LinkedHashMap<String, LinkedHashMap<String, String>> = linkedMapOf()

    infix fun String.with(value: String) { globalContent[this] = value }
    infix fun String.with(value: Number) { globalContent[this] = value.toString() }
    infix fun String.with(value: Boolean) { globalContent[this] = value.toString() }

    fun section(name: String, block: IniSectionBuilder.() -> Unit = {}) {
        require(name.isNotEmpty()) { "INI section name must not be empty" }

        val content = sectionContent.getOrPut(name) {
            sectionOrder += name
            linkedMapOf()
        }
        IniSectionBuilder(content).block()
    }
}

@OptIn(ExperimentalContracts::class)
inline fun buildIni(block: IniBuilder.() -> Unit): IniDocument {
    contract {
        callsInPlace(block, InvocationKind.EXACTLY_ONCE)
    }

    val builder = IniBuilder()
    builder.block()
    val sections: MutableList<IniSection> = []

    if (builder.globalContent.isNotEmpty()) {
        sections += IniSection(null, builder.globalContent.map { IniProperty(it.key, it.value) })
    }

    for (name in builder.sectionOrder) {
        val entries = builder.sectionContent.getValue(name)
        sections += IniSection(name, entries.map { IniProperty(it.key, it.value) })
    }

    return IniDocument(sections)
}

inline fun ini(block: IniBuilder.() -> Unit): IniDocument = buildIni(block)
