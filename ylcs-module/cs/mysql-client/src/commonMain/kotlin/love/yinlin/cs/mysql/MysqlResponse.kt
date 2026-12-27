package love.yinlin.cs.mysql

import kotlinx.serialization.json.JsonObject

internal sealed interface MysqlResponse {
    data class Execution(val result: MysqlExecutionResult) : MysqlResponse
    data class Row(val value: JsonObject?) : MysqlResponse
    data object MultipleRows : MysqlResponse
    data object RowsConsumed : MysqlResponse
}
