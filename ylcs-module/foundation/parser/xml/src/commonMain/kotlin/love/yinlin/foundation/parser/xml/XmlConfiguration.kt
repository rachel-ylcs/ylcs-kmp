package love.yinlin.foundation.parser.xml

data class XmlConfiguration(
    val maxDepth: Int = 256,
    val maxAttributes: Int = 1024,
) {
    init {
        require(maxDepth in 1 .. 512) { "maxDepth must be between 1 and 512" }
        require(maxAttributes > 0) { "maxAttributes must be positive" }
    }
}
