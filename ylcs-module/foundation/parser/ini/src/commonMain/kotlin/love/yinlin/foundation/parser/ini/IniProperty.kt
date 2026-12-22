package love.yinlin.foundation.parser.ini

import kotlinx.serialization.Serializable

@Serializable
data class IniProperty(val key: String, val value: String)
