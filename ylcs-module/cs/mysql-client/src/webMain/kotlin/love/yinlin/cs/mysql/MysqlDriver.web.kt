package love.yinlin.cs.mysql

import org.intellij.lang.annotations.Language

internal actual class MysqlDriver actual constructor(options: MysqlConfig) {
    actual fun command(@Language("SQL") sql: String): MysqlExecutionResult = MysqlExecutionResult(0L, null)
    actual fun run(@Language("SQL") sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse = MysqlResponse.NoRows
    actual fun executeStatement(@Language("SQL") sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse = MysqlResponse.NoRows
    actual fun close(): Unit = Unit
}
