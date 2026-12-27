package love.yinlin.cs.mysql

import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.serialization.Serializable
import love.yinlin.exception.catchingDefault
import love.yinlin.serialization.custom.TimeZoneSerializer
import love.yinlin.time.Clock
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@Serializable
data class MysqlConfig(
    val name: String = "mysql",
    val username: String = "root",
    val password: String = "",
    val host: String = "localhost",
    val port: Int = 3306,
    val tls: MysqlTLSMode = MysqlTLSMode.VERIFY_IDENTITY,
    val caFile: String? = null,
    @Serializable(with = TimeZoneSerializer::class) val timezone: TimeZone? = DefaultTimeZone,
    val maxPoolSize: Int = 10,
    val acquireTimeout: Duration = 10.seconds,
    val connectTimeout: Duration = 10.seconds,
    val commandTimeout: Duration = 30.seconds,
    val idleTimeout: Duration = 30.seconds,
    val maxLifetime: Duration = 30.minutes,
    val maxRows: Int = 100_000,
    val maxResultBytes: Long = 64L * 1024 * 1024,
) {
    companion {
        private val DefaultTimeZone = catchingDefault(TimeZone.UTC) { TimeZoneContext.System.get("Asia/Shanghai") }
    }

    init {
        require(name.isNotBlank() && username.isNotBlank() && host.isNotBlank())
        require(listOfNotNull(host, name, username, password, caFile, timezone?.id).none { '\u0000' in it })
        require(port in 1 .. 65535)
        require(maxPoolSize > 0 && maxRows > 0 && maxResultBytes > 0)
        require([acquireTimeout, connectTimeout, commandTimeout, idleTimeout, maxLifetime].all { it.isFinite() && it >= 1.milliseconds })
        require(caFile == null || tls == MysqlTLSMode.VERIFY_IDENTITY)
    }

    internal val sessionTimeZoneOffset: String? = timezone?.let {
        val minutes = it.offsetAt(Clock.CurrentInstant).totalSeconds / 60
        val sign = if (minutes < 0) '-' else '+'
        val amount = abs(minutes)
        "$sign${(amount / 60).toString().padStart(2, '0')}:${(amount % 60).toString().padStart(2, '0')}"
    }

    override fun toString(): String = "MysqlConfig"
}
