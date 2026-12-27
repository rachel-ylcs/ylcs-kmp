package love.yinlin.cs.mysql

import kotlinx.serialization.Serializable

@Serializable
enum class MysqlTLSMode {
    VERIFY_IDENTITY,
    REQUIRED,
    DISABLED,
}
