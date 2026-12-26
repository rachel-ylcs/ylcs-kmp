package love.yinlin.cs.mysql

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class MysqlClientOptions(
    val database: String,
    val username: String,
    val password: String = "",
    val host: String = "localhost",
    val port: Int = 3306,
    val tls: MysqlTlsMode = MysqlTlsMode.VERIFY_IDENTITY,
    val caFile: String? = null,
    val nativeLibraryPath: String? = null,
    val nativePluginDirectory: String? = null,
    val sessionTimeZone: String? = null,
    val maxConnections: Int = 10,
    val acquireTimeout: Duration = 10.seconds,
    val connectTimeout: Duration = 10.seconds,
    val commandTimeout: Duration = 30.seconds,
    val idleTimeout: Duration = 30.seconds,
    val maxLifetime: Duration = 30.minutes,
    val maxRows: Int = 100_000,
    val maxResultBytes: Long = 64L * 1024 * 1024,
) {
    init {
        require(database.isNotBlank() && username.isNotBlank() && host.isNotBlank())
        require(listOfNotNull(host, database, username, password, caFile, nativeLibraryPath, nativePluginDirectory, sessionTimeZone).none { '\u0000' in it })
        require(port in 1 .. 65535)
        require(maxConnections > 0 && maxRows > 0 && maxResultBytes > 0)
        require(listOf(acquireTimeout, connectTimeout, commandTimeout, idleTimeout, maxLifetime).all { it.isFinite() && it.isPositive() })
        require(caFile == null || tls == MysqlTlsMode.VERIFY_IDENTITY)
    }
}

enum class MysqlTlsMode {
    VERIFY_IDENTITY,
    REQUIRED,
    DISABLED,
}
