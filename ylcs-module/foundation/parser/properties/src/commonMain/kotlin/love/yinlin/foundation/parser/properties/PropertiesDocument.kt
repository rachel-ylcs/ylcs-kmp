package love.yinlin.foundation.parser.properties

import kotlinx.serialization.Serializable
import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.reflect.metaClassName
import love.yinlin.serialization.StringSerializer

@Serializable(PropertiesDocument.Serializer::class)
class PropertiesDocument private constructor(
    private val content: Map<String, String>,
    @Suppress("unused") owned: Unit,
) : Map<String, String> by content {
    constructor(entries: Map<String, String>) : this(entries.toMap(), Unit)

    companion {
        internal fun parsed(entries: Map<String, String>): PropertiesDocument = PropertiesDocument(entries, Unit)
    }

    @OptIn(CompatibleRachelApi::class)
    object Serializer : StringSerializer<PropertiesDocument>(metaClassName<PropertiesDocument>()) {
        override fun encode(value: PropertiesDocument): String = Properties.encodeToString(value)
        override fun decode(value: String): PropertiesDocument = Properties.parse(value)
    }

    override fun equals(other: Any?): Boolean = other is PropertiesDocument && content == other.content
    override fun hashCode(): Int = content.hashCode()
}
