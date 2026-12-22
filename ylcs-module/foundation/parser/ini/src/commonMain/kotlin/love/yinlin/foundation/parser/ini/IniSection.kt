package love.yinlin.foundation.parser.ini

class IniSection(val name: String?, properties: List<IniProperty>) : Iterable<IniProperty> {
    val properties: List<IniProperty> = properties.toList()

    init {
        val keys = HashSet<String>()
        for (property in this.properties) {
            require(keys.add(property.key)) { "Duplicate key '${property.key}' in INI section" }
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
