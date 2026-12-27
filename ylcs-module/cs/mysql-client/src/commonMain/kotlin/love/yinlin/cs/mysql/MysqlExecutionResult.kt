package love.yinlin.cs.mysql

internal data class MysqlExecutionResult(
    val affectedRows: Long,
    val lastInsertId: ULong?
)
