package love.yinlin.foundation.parser.properties

enum class PropertiesEncoding { ISO_8859_1, UTF_8 }

enum class PropertiesDuplicateKeyPolicy { LastWins, FirstWins, Reject }

/**
 * Java Properties 解析配置。
 *
 * [encoding] 仅在解析 `ByteArray` 输入时生效；`String` 输入按调用方已经解码后的字符处理。
 * 默认按 Java `Properties.load(InputStream)` 的 ISO-8859-1 规则解码字节，重复键后写覆盖先写。
 */
data class PropertiesConfiguration(
    val encoding: PropertiesEncoding = PropertiesEncoding.ISO_8859_1,
    val duplicateKeys: PropertiesDuplicateKeyPolicy = PropertiesDuplicateKeyPolicy.LastWins,
)
