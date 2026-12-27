package love.yinlin.cs.mysql

import love.yinlin.platform.unsupportedPlatform
import org.intellij.lang.annotations.Language

internal actual class MysqlDriver actual constructor(options: MysqlConfig) {
    actual fun command(@Language("SQL") sql: String): MysqlExecutionResult = unsupportedPlatform()
    actual fun run(@Language("SQL") sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse = unsupportedPlatform()
    actual fun executeStatement(@Language("SQL") sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse = unsupportedPlatform()
    actual fun close(): Unit = unsupportedPlatform()
}
