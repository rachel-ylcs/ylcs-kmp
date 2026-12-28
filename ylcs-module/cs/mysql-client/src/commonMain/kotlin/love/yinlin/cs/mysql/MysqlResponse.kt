package love.yinlin.cs.mysql

import kotlinx.serialization.json.JsonObject

internal sealed interface MysqlResponse {
    data class Execution(val result: MysqlExecutionResult) : MysqlResponse
    sealed interface SingleRow : MysqlResponse
    data class Row(val value: JsonObject) : SingleRow
    class ScalarRow(val value: MysqlRowDecoder.Scalars) : SingleRow
    data object NoRows : MysqlResponse
    data object MultipleRows : MysqlResponse
    data object RowsConsumed : MysqlResponse
}
