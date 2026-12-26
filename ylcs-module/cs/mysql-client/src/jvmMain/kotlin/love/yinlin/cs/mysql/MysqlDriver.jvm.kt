package love.yinlin.cs.mysql

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Statement
import java.sql.Types
import java.util.Properties

internal actual val mysqlIoDispatcher get() = Dispatchers.IO

internal actual suspend fun openMysqlConnection(options: MysqlClientOptions): MysqlDriverConnection = withContext(mysqlIoDispatcher) {
    val host = options.host.removeSurrounding("[", "]")
    require(host.matches(Regex("[A-Za-z0-9_.:%-]+"))) { "Invalid MySQL host" }
    val authority = if (':' in host) "[$host]" else host
    val database = buildString {
        val hex = "0123456789ABCDEF"
        for (item in options.database.encodeToByteArray()) {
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
            MysqlTlsMode.VERIFY_IDENTITY -> "verify-full"
            MysqlTlsMode.REQUIRED -> "trust"
            MysqlTlsMode.DISABLED -> "disable"
        })
        options.caFile?.let { setProperty("serverSslCert", it) }
    }
    val handle = try {
        org.mariadb.jdbc.Driver().connect("jdbc:mariadb://$authority:${options.port}/$database", properties)
            ?: throw MysqlConnectionException("MariaDB JDBC rejected the MySQL connection URL")
    } catch (error: SQLException) {
        throw MysqlConnectionException("MySQL connection setup failed (code ${error.errorCode}, SQLSTATE ${error.sqlState})", error, error.errorCode, error.sqlState)
    }
    try {
        val connection = JdbcMysqlConnection(handle, options)
        options.sessionTimeZone?.let { connection.run("SET time_zone = ?", [MysqlParameter.Text(it.encodeToByteArray())]) }
        connection
    } catch (error: Throwable) {
        handle.close()
        throw error
    }
}

private class JdbcMysqlConnection(private val handle: Connection, private val options: MysqlClientOptions) : MysqlDriverConnection {
    override fun command(sql: String): MysqlExecutionResult = jdbc {
        require(sql.isNotBlank() && '\u0000' !in sql)
        handle.createStatement().use { statement ->
            statement.queryTimeout = options.commandTimeout.mysqlSeconds()
            if (statement.execute(sql, Statement.RETURN_GENERATED_KEYS)) throw MysqlException("MySQL statement produced a result set")
            statement.execution().also { statement.checkSingleResult() }
        }
    }

    override fun run(sql: String, parameters: List<MysqlParameter>): MysqlResponse {
        require(sql.isNotBlank() && '\u0000' !in sql)
        return jdbc {
            handle.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { statement ->
                statement.queryTimeout = options.commandTimeout.mysqlSeconds()
                parameters.forEachIndexed { index, value -> statement.bind(index + 1, value) }
                val response = if (statement.execute()) {
                    val result = statement.resultSet.use { read(it) }
                    MysqlResponse(result, MysqlExecutionResult(0, null))
                }
                else MysqlResponse(null, statement.execution())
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
        if (moreResults || updateCount != -1) throw MysqlException("Multiple MySQL result sets are unsupported")
    }

    private inline fun <T> jdbc(block: () -> T): T {
        try {
            return block()
        } catch (error: SQLException) {
            val state = error.sqlState
            if (state?.startsWith("08") == true || error.errorCode in 2000 .. 2999 || error.errorCode == 0) {
                throw MysqlConnectionException("MySQL JDBC statement failed (code ${error.errorCode}, SQLSTATE $state)", error, error.errorCode, state)
            }
            throw MysqlServerException(error.errorCode, state, error.message ?: "MySQL statement failed", error)
        }
    }

    override fun close() = handle.close()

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

    private fun read(result: ResultSet): MysqlResultSet {
        val meta = result.metaData
        val columns = List(meta.columnCount) { index ->
            val i = index + 1
            val name = meta.getColumnTypeName(i).uppercase()
            val type = jdbcMysqlType(name.removeSuffix(" UNSIGNED"))
            MysqlColumn(meta.getColumnLabel(i), type, name.endsWith(" UNSIGNED") ||
                (type in unsignedTypes && !meta.isSigned(i)))
        }
        var remaining = options.maxResultBytes
        val rows = mutableListOf<MysqlRow>()
        while (result.next()) {
            if (rows.size == options.maxRows) throw MysqlResultLimitException()
            val values = columns.mapIndexed { index, column ->
                val i = index + 1
                if (column.binary) {
                    result.getBytes(i)?.let {
                        remaining -= it.size
                        if (remaining < 0) throw MysqlResultLimitException()
                        MysqlValue.Binary(it)
                    }
                }
                else {
                    result.getString(i)?.let {
                        remaining -= it.encodeToByteArray().size
                        if (remaining < 0) throw MysqlResultLimitException()
                        MysqlValue.Text(it)
                    }
                }
            }
            rows.add(MysqlRow(columns, values))
        }
        return MysqlResultSet(columns, rows)
    }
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
