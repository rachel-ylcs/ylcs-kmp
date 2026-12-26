package love.yinlin.cs.mysql

interface MysqlExecutor {
    suspend fun query(sql: String, vararg arguments: Any?): MysqlResultSet
    suspend fun execute(sql: String, vararg arguments: Any?): MysqlExecutionResult
}
