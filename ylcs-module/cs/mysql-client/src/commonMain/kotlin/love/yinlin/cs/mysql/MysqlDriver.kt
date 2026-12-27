package love.yinlin.cs.mysql

import org.intellij.lang.annotations.Language

internal expect class MysqlDriver(options: MysqlConfig) {
    fun command(@Language("SQL") sql: String): MysqlExecutionResult
    fun run(@Language("SQL") sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse
    fun executeStatement(@Language("SQL") sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse
    fun close()
}
