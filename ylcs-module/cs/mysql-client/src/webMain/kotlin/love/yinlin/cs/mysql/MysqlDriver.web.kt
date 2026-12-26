package love.yinlin.cs.mysql

import kotlinx.coroutines.Dispatchers

internal actual val mysqlIoDispatcher get() = Dispatchers.Default

internal actual suspend fun openMysqlConnection(options: MysqlClientOptions): MysqlDriverConnection =
    throw MysqlUnsupportedPlatformException()
