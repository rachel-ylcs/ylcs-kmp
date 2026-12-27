package love.yinlin.cs.mysql

sealed class MysqlException private constructor(message: String, cause: Throwable? = null) : RuntimeException(message, cause) {
    class Server internal constructor(val nativeCode: Int, val sqlState: String?, message: String, cause: Throwable? = null) : MysqlException(message, cause) {
        val isDuplicateKey: Boolean get() = nativeCode == 1062
    }

    class Connection internal constructor(message: String, cause: Throwable? = null, val nativeCode: Int? = null, val sqlState: String? = null) : MysqlException(message, cause)

    class Driver internal constructor(message: String) : MysqlException(message)
    class ClientClosed internal constructor() : MysqlException("MySQL client is closed")
    class AcquireTimeout internal constructor() : MysqlException("Timed out waiting for a MySQL connection")
    class ResultLimit internal constructor() : MysqlException("MySQL result exceeds the configured row or byte limit")
    class EmptyResult internal constructor() : MysqlException("MySQL query did not return any rows")
    class RowCount internal constructor(val rowCount: Int) : MysqlException("MySQL query expected exactly one row but returned at least $rowCount")
    class ResultDecoding internal constructor(val rowNumber: Int, cause: Throwable) : MysqlException("Could not decode MySQL result row $rowNumber", cause)
}
