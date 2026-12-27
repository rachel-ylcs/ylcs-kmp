package love.yinlin.cs.mysql

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.intellij.lang.annotations.Language
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Statement
import java.sql.Types
import java.util.Properties

internal actual class MysqlDriver private constructor(private val handle: Connection, private val options: MysqlConfig) {
    actual constructor(options: MysqlConfig) : this(connect(options), options) {
        try {
            options.sessionTimeZoneOffset?.let { run("SET time_zone = ?", [MysqlParameter.Text(it.encodeToByteArray())], MysqlResultMode.EXECUTION) }
        }
        catch (error: Throwable) {
            handle.close()
            throw error
        }
    }

    private companion object {
        fun connect(options: MysqlConfig): Connection {
            val host = options.host.removeSurrounding("[", "]")
            require(host.matches(Regex("[A-Za-z0-9_.:%-]+"))) { "Invalid MySQL host" }
            val authority = if (':' in host) "[$host]" else host
            val database = buildString {
                val hex = "0123456789ABCDEF"
                for (item in options.name.encodeToByteArray()) {
                    val value = item.toInt() and 255
                    val char = value.toChar()
                    if (value < 128 && (char.isLetterOrDigit() || char in "-._~")) append(char)
                    else {
                        append('%')
                        append(hex[value ushr 4])
                        append(hex[value and 15])
                    }
                }
            }
            val properties = Properties().apply {
                setProperty("user", options.username)
                setProperty("password", options.password)
                setProperty("useServerPrepStmts", "true")
                setProperty("allowLocalInfile", "false")
                setProperty("connectTimeout", options.connectTimeout.inWholeMilliseconds.coerceIn(1, Int.MAX_VALUE.toLong()).toString())
                setProperty("socketTimeout", options.commandTimeout.inWholeMilliseconds.coerceIn(1, Int.MAX_VALUE.toLong()).toString())
                setProperty("sslMode", when (options.tls) {
                    MysqlTLSMode.VERIFY_IDENTITY -> "verify-full"
                    MysqlTLSMode.REQUIRED -> "trust"
                    MysqlTLSMode.DISABLED -> "disable"
                })
                options.caFile?.let { setProperty("serverSslCert", it) }
            }
            return try {
                org.mariadb.jdbc.Driver().connect("jdbc:mariadb://$authority:${options.port}/$database", properties)
                    ?: throw MysqlException.Connection("MariaDB JDBC rejected the MySQL connection URL")
            }
            catch (error: SQLException) {
                throw MysqlException.Connection("MySQL connection setup failed (code ${error.errorCode}, SQLSTATE ${error.sqlState})", error, error.errorCode, error.sqlState)
            }
        }
    }

    actual fun command(@Language("SQL") sql: String): MysqlExecutionResult = jdbc {
        require(sql.isNotBlank() && '\u0000' !in sql)
        handle.createStatement().use { statement ->
            statement.queryTimeout = options.commandTimeout.mysqlSeconds()
            if (statement.execute(sql, Statement.RETURN_GENERATED_KEYS)) throw MysqlException.Driver("MySQL statement produced a result set")
            statement.execution().also { statement.checkSingleResult() }
        }
    }

    actual fun run(@Language("SQL") sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse {
        require(sql.isNotBlank() && '\u0000' !in sql)
        return jdbc {
            handle.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { statement ->
                statement.queryTimeout = options.commandTimeout.mysqlSeconds()
                parameters.forEachIndexed { index, value -> statement.bind(index + 1, value) }
                val response = if (statement.execute()) statement.resultSet.use { read(it, mode) }
                else MysqlResponse.Execution(statement.execution())
                statement.checkSingleResult()
                response
            }
        }
    }

    private fun Statement.execution(): MysqlExecutionResult {
        // Android's JDBC interface does not declare getLargeUpdateCount.
        val affected = if (this is org.mariadb.jdbc.Statement) getLargeUpdateCount() else updateCount.toLong()
        val generated = generatedKeys.use { if (it.next()) it.getString(1)?.toULongOrNull() else null }
        return MysqlExecutionResult(affected.coerceAtLeast(0), generated?.takeUnless { it == 0UL })
    }

    private fun Statement.checkSingleResult() {
        if (moreResults || updateCount != -1) throw MysqlException.Driver("Multiple MySQL result sets are unsupported")
    }

    private inline fun <T> jdbc(block: () -> T): T {
        try {
            return block()
        } catch (error: SQLException) {
            val state = error.sqlState
            if (state?.startsWith("08") == true || error.errorCode in 2000 .. 2999 || error.errorCode == 0) {
                throw MysqlException.Connection("MySQL JDBC statement failed (code ${error.errorCode}, SQLSTATE $state)", error, error.errorCode, state)
            }
            throw MysqlException.Server(error.errorCode, state, error.message ?: "MySQL statement failed", error)
        }
    }

    actual fun executeStatement(@Language("SQL") sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse =
        if (mode == MysqlResultMode.EXECUTION && parameters.isEmpty()) MysqlResponse.Execution(command(sql))
        else run(sql, parameters, mode)

    actual fun close() = handle.close()

    private fun PreparedStatement.bind(index: Int, parameter: MysqlParameter) {
        when (parameter) {
            MysqlParameter.Null -> setNull(index, Types.NULL)
            is MysqlParameter.Text -> setString(index, parameter.bytes.decodeToString())
            is MysqlParameter.Binary -> setBytes(index, parameter.bytes)
            is MysqlParameter.Signed -> setLong(index, parameter.value)
            is MysqlParameter.Unsigned -> setBigDecimal(index, parameter.value.toString().toBigDecimal())
            is MysqlParameter.Floating -> setDouble(index, parameter.value)
        }
    }

    private fun read(result: ResultSet, mode: MysqlResultMode): MysqlResponse {
        val meta = result.metaData
        val columns = List(meta.columnCount) { index ->
            val i = index + 1
            val name = meta.getColumnTypeName(i).uppercase()
            val type = jdbcMysqlType(name.removeSuffix(" UNSIGNED"))
            MysqlColumn(meta.getColumnLabel(i), type, name.endsWith(" UNSIGNED") ||
                (type in unsignedTypes && !meta.isSigned(i)))
        }
        var remaining = options.maxResultBytes
        return readMysqlRows(mode, options.maxRows, columns, result::next) { index, column ->
            val i = index + 1
            val kind = column.kind
            val scalar = when (kind) {
                MysqlColumnKind.BOOLEAN -> result.getBoolean(i).let { if (result.wasNull()) JsonNull else mysqlJsonBoolean(it) }
                MysqlColumnKind.INTEGER -> result.getLong(i).let { if (result.wasNull()) JsonNull else JsonPrimitive(it) }
                MysqlColumnKind.UNSIGNED_BIGINT -> JsonPrimitive(result.getObject(i) as Number?)
                MysqlColumnKind.FLOAT -> result.getFloat(i).let { if (result.wasNull()) JsonNull else JsonPrimitive(it) }
                MysqlColumnKind.DOUBLE -> result.getDouble(i).let { if (result.wasNull()) JsonNull else JsonPrimitive(it) }
                MysqlColumnKind.BIT, MysqlColumnKind.BYTES -> {
                    val bytes = result.getBytes(i) ?: return@readMysqlRows JsonNull
                    remaining -= bytes.size
                    if (remaining < 0) throw MysqlException.ResultLimit()
                    return@readMysqlRows if (kind == MysqlColumnKind.BIT) mysqlJsonBoolean(bytes.any { it != 0.toByte() })
                    else mysqlJsonBytes(bytes)
                }
                MysqlColumnKind.TEXT -> {
                    val text = result.getString(i) ?: return@readMysqlRows JsonNull
                    remaining -= text.mysqlUtf8Size()
                    if (remaining < 0) throw MysqlException.ResultLimit()
                    return@readMysqlRows column.textToJson(text)
                }
            }
            if (scalar !== JsonNull) remaining -= if (kind == MysqlColumnKind.BOOLEAN) 1 else scalar.content.length
            if (remaining < 0) throw MysqlException.ResultLimit()
            scalar
        }
    }
}

private fun String.mysqlUtf8Size(): Long {
    var size = length.toLong()
    var i = 0
    while (i < length) {
        val char = this[i++]
        when {
            char.code < 0x80 -> Unit
            char.code < 0x800 -> size++
            char.isHighSurrogate() && i < length && this[i].isLowSurrogate() -> {
                size += 2
                i++
            }
            !char.isSurrogate() -> size += 2
        }
    }
    return size
}

private val unsignedTypes: Set<MysqlType> = [
    MysqlType.TINYINT, MysqlType.SMALLINT, MysqlType.MEDIUMINT, MysqlType.INT, MysqlType.BIGINT,
    MysqlType.FLOAT, MysqlType.DOUBLE, MysqlType.DECIMAL,
]

private fun jdbcMysqlType(type: String): MysqlType = when (type) {
    "BOOL", "BOOLEAN" -> MysqlType.BOOLEAN
    "INTEGER" -> MysqlType.INT
    "REAL" -> MysqlType.DOUBLE
    "NUMERIC" -> MysqlType.DECIMAL
    "TINYTEXT", "MEDIUMTEXT", "LONGTEXT" -> MysqlType.TEXT
    "TINYBLOB", "MEDIUMBLOB", "LONGBLOB" -> MysqlType.BLOB
    "POINT", "LINESTRING", "POLYGON", "MULTIPOINT", "MULTILINESTRING", "MULTIPOLYGON", "GEOMETRYCOLLECTION" -> MysqlType.GEOMETRY
    else -> MysqlType.entries.firstOrNull { it.name == type } ?: MysqlType.UNKNOWN
}
