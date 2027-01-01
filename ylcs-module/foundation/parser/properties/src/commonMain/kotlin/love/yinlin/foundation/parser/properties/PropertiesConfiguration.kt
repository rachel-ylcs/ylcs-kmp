package love.yinlin.foundation.parser.properties

/**
 * Java Properties 解析配置
 */
data class PropertiesConfiguration(
    val encoding: PropertiesEncoding = PropertiesEncoding.ISO_8859_1,
    val duplicateKeys: PropertiesDuplicateKeyPolicy = PropertiesDuplicateKeyPolicy.LastWins,
)
