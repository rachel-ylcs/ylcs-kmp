package love.yinlin.foundation.parser.ini

import kotlinx.serialization.Serializable
import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.reflect.metaClassName
import love.yinlin.serialization.StringSerializer

@Serializable(IniDocument.Serializer::class)
class IniDocument private constructor(val sections: List<IniSection>, validated: Boolean) {
    companion {
        internal fun parsed(sections: List<IniSection>): IniDocument = IniDocument(sections, true)
    }

    constructor(sections: List<IniSection>) : this(sections.toList(), false)

    init {
        if (!validated) {
            val names: MutableSet<String?> = []
            for (section in sections) {
                require(names.add(section.name)) { "Duplicate section name '${section.name}' in INI document" }
            }
        }
    }

    val isEmpty: Boolean get() = sections.isEmpty()
    val isNotEmpty: Boolean get() = sections.isNotEmpty()

    val global: IniSection? get() = sections.firstOrNull { it.name == null }

    fun section(name: String): IniSection? = sections.firstOrNull { it.name == name }
    fun properties(section: String?): Map<String, String> = this[section]?.toMap() ?: emptyMap()

    operator fun get(section: String?): IniSection? = sections.firstOrNull { it.name == section }
    operator fun get(section: String?, key: String): String? = this[section]?.get(key)

    @OptIn(CompatibleRachelApi::class)
    object Serializer : StringSerializer<IniDocument>(metaClassName<IniDocument>()) {
        override fun encode(value: IniDocument): String = Ini.encodeToString(value)
        override fun decode(value: String): IniDocument = Ini.parse(value)
    }

    override fun equals(other: Any?): Boolean = other is IniDocument && sections == other.sections
    override fun hashCode(): Int = sections.hashCode()
}
