package love.yinlin.foundation.parser.ini

class IniSection private constructor(val name: String?, val properties: List<IniProperty>, validated: Boolean) : Iterable<IniProperty> {
    companion {
        internal fun parsed(name: String?, properties: List<IniProperty>): IniSection = IniSection(name, properties, true)
    }

    constructor(name: String?, properties: List<IniProperty>) : this(name, properties.toList(), false)

    init {
        if (!validated) {
            val keys: MutableSet<String> = []
            for (property in properties) {
                require(keys.add(property.key)) { "Duplicate key '${property.key}' in INI section" }
            }
        }
    }

    val size: Int get() = properties.size
    val isEmpty: Boolean get() = properties.isEmpty()
    val isNotEmpty: Boolean get() = properties.isNotEmpty()
    val keys: Set<String> get() = properties.mapTo(linkedSetOf()) { it.key }

    operator fun get(key: String): String? = properties.firstOrNull { it.key == key }?.value

    fun toMap(): Map<String, String> = properties.associateTo(linkedMapOf()) { it.key to it.value }

    override fun iterator(): Iterator<IniProperty> = properties.iterator()

    override fun equals(other: Any?): Boolean = other is IniSection && name == other.name && properties == other.properties

    override fun hashCode(): Int = 31 * (name?.hashCode() ?: 0) + properties.hashCode()
}
