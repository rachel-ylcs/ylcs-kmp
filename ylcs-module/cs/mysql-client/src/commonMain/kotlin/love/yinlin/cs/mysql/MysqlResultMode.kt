package love.yinlin.cs.mysql

import kotlinx.serialization.json.JsonObject

internal sealed interface MysqlResultMode {
    data object EXECUTION : MysqlResultMode
    data object SINGLE : MysqlResultMode
    class EachRow(val consume: (JsonObject) -> Unit) : MysqlResultMode
}
