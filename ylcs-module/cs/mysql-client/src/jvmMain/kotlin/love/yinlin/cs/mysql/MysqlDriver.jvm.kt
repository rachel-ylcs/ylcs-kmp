package love.yinlin.cs.mysql

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import love.yinlin.cs.mysql.MysqlRowDecoder.Kind
import love.yinlin.exception.throwClean
import org.intellij.lang.annotations.Language
import java.sql.*
import java.util.Properties

internal actual class MysqlDriver private constructor(private val handle: Connection, private val options: MysqlConfig) {
    actual constructor(options: MysqlConfig) : this(connect(options), options) {
        throwClean({
            options.sessionTimeZoneOffset?.let {
                run("SET time_zone = ?", [MysqlParameter.Text(it.encodeToByteArray())], MysqlResultMode.EXECUTION)
            }
        }, handle::close)
    }

    companion {
        private val HostRegex = Regex("[A-Za-z0-9_.:%-]+")

        private fun mysqlUtf8Size(text: String): Long {
            val length = text.length
            var size = length.toLong()
            var i = 0
            while (i < length) {
                val char = text[i++]
                when {
                    char.code < 0x80 -> Unit
                    char.code < 0x800 -> size++
                    char.isHighSurrogate() && i < length && text[i].isLowSurrogate() -> {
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

        private val mysqlTypesByName = MysqlType.entries.associateBy { it.name }

        private fun jdbcMysqlType(type: String): MysqlType = when (type) {
            "BOOL", "BOOLEAN" -> MysqlType.BOOLEAN
            "INTEGER" -> MysqlType.INT
            "REAL" -> MysqlType.DOUBLE
            "NUMERIC" -> MysqlType.DECIMAL
            "TINYTEXT", "MEDIUMTEXT", "LONGTEXT" -> MysqlType.TEXT
            "TINYBLOB", "MEDIUMBLOB", "LONGBLOB" -> MysqlType.BLOB
            "POINT", "LINESTRING", "POLYGON", "MULTIPOINT", "MULTILINESTRING", "MULTIPOLYGON", "GEOMETRYCOLLECTION" -> MysqlType.GEOMETRY
            else -> mysqlTypesByName[type] ?: MysqlType.UNKNOWN
        }

        private fun connect(options: MysqlConfig): Connection {
            val host = options.host.removeSurrounding("[", "]")

            require(host.matches(HostRegex)) { "Invalid MySQL host" }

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
                org.mariadb.jdbc.Driver().connect("jdbc:mariadb://$authority:${options.port}/$database", properties) ?: throw MysqlException.Connection("MariaDB JDBC rejected the MySQL connection URL")
            }
            catch (error: SQLException) {
                throw MysqlException.Connection("MySQL connection setup failed (code ${error.errorCode}, SQLSTATE ${error.sqlState})", error, error.errorCode, error.sqlState)
            }
        }
    }

    private fun Statement.execution(): MysqlExecutionResult {
        val affected = if (this is org.mariadb.jdbc.Statement) largeUpdateCount else updateCount.toLong()
        val generated = generatedKeys.use {
            if (it.next()) it.getString(1)?.toULongOrNull() else null
        }
        return MysqlExecutionResult(affected.coerceAtLeast(0), generated?.takeUnless { it == 0UL })
    }

    private fun Statement.checkSingleResult() {
        if (moreResults || updateCount != -1) throw MysqlException.Driver("Multiple MySQL result sets are unsupported")
    }

    private inline fun <T> jdbc(block: () -> T): T = try {
        block()
    } catch (error: SQLException) {
        val state = error.sqlState
        if (state?.startsWith("08") == true || error.errorCode in 2000 .. 2999 || error.errorCode == 0) {
            throw MysqlException.Connection("MySQL JDBC statement failed (code ${error.errorCode}, SQLSTATE $state)", error, error.errorCode, state)
        }
        throw MysqlException.Server(error.errorCode, state, error.message ?: "MySQL statement failed", error)
    }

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
        val decoder = mode.decoder

        val columns = List(meta.columnCount) { index ->
            val i = index + 1
            val name = meta.getColumnTypeName(i).uppercase()
            val type = jdbcMysqlType(name.removeSuffix(" UNSIGNED"))
            decoder.column(meta.getColumnLabel(i), type, name.endsWith(" UNSIGNED") || (type in unsignedTypes && !meta.isSigned(i)))
        }

        var remaining = options.maxResultBytes

        return MysqlRowDecoder.read(mode, options.maxRows, columns, result::next) cell@{ index, column ->
            val i = index + 1

            val scalar = when (val kind = column.kind) {
                Kind.BOOLEAN -> {
                    val value = result.getBoolean(i)

                    if (result.wasNull()) return@cell JsonNull

                    if (--remaining < 0) throw MysqlException.ResultLimit()

                    return@cell column.boolean(value)
                }
                Kind.INTEGER -> result.getLong(i).let {
                    if (result.wasNull()) JsonNull else JsonPrimitive(it)
                }
                Kind.UNSIGNED_BIGINT -> JsonPrimitive(result.getObject(i) as Number?)
                Kind.FLOAT -> result.getFloat(i).let {
                    if (result.wasNull()) JsonNull else JsonPrimitive(it)
                }
                Kind.DOUBLE -> result.getDouble(i).let {
                    if (result.wasNull()) JsonNull else JsonPrimitive(it)
                }
                Kind.BIT, Kind.BYTES -> {
                    val bytes = result.getBytes(i) ?: return@cell JsonNull

                    remaining -= bytes.size

                    if (remaining < 0) throw MysqlException.ResultLimit()

                    return@cell if (kind == Kind.BIT) column.boolean(bytes.any { it != 0.toByte() }) else MysqlRowDecoder.bytes(bytes)
                }
                Kind.TEXT -> {
                    val text = result.getString(i) ?: return@cell JsonNull

                    remaining -= mysqlUtf8Size(text)

                    if (remaining < 0) throw MysqlException.ResultLimit()

                    return@cell column.text(text)
                }
            }

            if (scalar !== JsonNull) remaining -= scalar.content.length

            if (remaining < 0) throw MysqlException.ResultLimit()

            column.number(scalar)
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

                val response = if (statement.execute()) statement.resultSet.use { read(it, mode) } else MysqlResponse.Execution(statement.execution())
                statement.checkSingleResult()
                response
            }
        }
    }

    actual fun executeStatement(@Language("SQL") sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse = if (mode == MysqlResultMode.EXECUTION && parameters.isEmpty()) MysqlResponse.Execution(command(sql)) else run(sql, parameters, mode)

    actual fun close() = handle.close()
}
