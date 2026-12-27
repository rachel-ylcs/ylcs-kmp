package love.yinlin.cs.mysql

import kotlinx.coroutines.CoroutineDispatcher
import kotlin.time.Duration

internal sealed interface MysqlParameter {
    data object Null : MysqlParameter
    data class Text(val bytes: ByteArray) : MysqlParameter
    data class Binary(val bytes: ByteArray) : MysqlParameter
    data class Signed(val value: Long) : MysqlParameter
    data class Unsigned(val value: ULong) : MysqlParameter
    data class Floating(val value: Double) : MysqlParameter
}

internal fun mysqlParameters(args: Array<out Any?>): List<MysqlParameter> = args.map {
    when (it) {
        null -> MysqlParameter.Null
        is String -> MysqlParameter.Text(it.encodeToByteArray())
        is Char -> MysqlParameter.Text(it.toString().encodeToByteArray())
        is ByteArray -> MysqlParameter.Binary(it)
        is Boolean -> MysqlParameter.Signed(if (it) 1L else 0L)
        is Byte, is Short, is Int, is Long -> MysqlParameter.Signed((it as Number).toLong())
        is UByte -> MysqlParameter.Unsigned(it.toULong())
        is UShort -> MysqlParameter.Unsigned(it.toULong())
        is UInt -> MysqlParameter.Unsigned(it.toULong())
        is ULong -> MysqlParameter.Unsigned(it)
        is Float, is Double -> MysqlParameter.Floating((it as Number).toDouble())
        else -> throw IllegalArgumentException("Unsupported MySQL parameter type")
    }
}

internal interface MysqlDriverConnection {
    fun command(sql: String): MysqlExecutionResult
    fun run(sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse
    fun close()
}

internal fun MysqlDriverConnection.executeStatement(sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse =
    if (mode == MysqlResultMode.EXECUTION && parameters.isEmpty()) MysqlResponse.Execution(command(sql))
    else run(sql, parameters, mode)

internal expect val mysqlIoDispatcher: CoroutineDispatcher
internal expect suspend fun openMysqlConnection(options: MysqlConfig): MysqlDriverConnection

internal fun Duration.mysqlSeconds(): Int = ((inWholeNanoseconds.coerceAtLeast(1) - 1) / 1_000_000_000L + 1)
    .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
