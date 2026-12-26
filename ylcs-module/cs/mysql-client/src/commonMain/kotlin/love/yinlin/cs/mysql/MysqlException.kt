package love.yinlin.cs.mysql

open class MysqlException internal constructor(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class MysqlServerException internal constructor(
    val nativeCode: Int,
    val sqlState: String?,
    message: String,
    cause: Throwable? = null,
) : MysqlException(message, cause) {
    val isDuplicateKey: Boolean get() = nativeCode == 1062
}

class MysqlConnectionException internal constructor(
    message: String,
    cause: Throwable? = null,
    val nativeCode: Int? = null,
    val sqlState: String? = null,
) : MysqlException(message, cause)
class MysqlDriverException internal constructor(message: String) : MysqlException(message)
class MysqlClientClosedException internal constructor() : MysqlException("MySQL client is closed")
class MysqlAcquireTimeoutException internal constructor() : MysqlException("Timed out waiting for a MySQL connection")
class MysqlResultLimitException internal constructor() : MysqlException("MySQL result exceeds the configured row or byte limit")
class MysqlUnsupportedPlatformException internal constructor() : UnsupportedOperationException("MySQL client requires a native or JVM driver")
