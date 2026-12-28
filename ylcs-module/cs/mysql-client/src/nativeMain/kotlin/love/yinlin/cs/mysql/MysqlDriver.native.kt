@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.cs.mysql

import kotlinx.cinterop.*
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import love.yinlin.cs.mysql.MysqlRowDecoder.Kind
import love.yinlin.cs.mysql.connector.*
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import love.yinlin.exception.throwSuppressed
import org.intellij.lang.annotations.Language

@OptIn(UnsafeNumber::class)
internal actual class MysqlDriver private constructor(
    private val handle: COpaquePointer,
    private val options: MysqlConfig,
) {
    actual constructor(options: MysqlConfig) : this(connect(options), options) {
        throwSuppressed({
            options.sessionTimeZoneOffset?.let {
                run("SET time_zone = ?", [MysqlParameter.Text(it.encodeToByteArray())], MysqlResultMode.EXECUTION)
            }
        }, ::close)
    }

    companion {
        private const val MAX_CACHED_STATEMENTS = 32
        private const val MAX_CACHED_SQL_LENGTH = 16_384
        private const val MAX_CACHED_RESULT_COLUMNS = 64
        private const val MAX_CACHED_PARAMETERS = 64
        private const val RESULT_BYTES_CAPACITY = 4096
        private const val HEX_DIGITS = "0123456789ABCDEF"
        private val HexByByte = IntArray(256) { (HEX_DIGITS[it shr 4].code shl 16) or HEX_DIGITS[it and 15].code }
        private val SmallIntegers = Array(256) { JsonPrimitive(it) }

        private val SQLStartTransaction = "START TRANSACTION".encodeToByteArray()
        private val SQLStartReadOnlyTransaction = "START TRANSACTION READ ONLY".encodeToByteArray()
        private val SQLCommit = "COMMIT".encodeToByteArray()
        private val SQLRollback = "ROLLBACK".encodeToByteArray()

        private fun mysqlJsonHex(bytes: ByteArray, size: Int, chars: CharArray): JsonPrimitive {
            var offset = 0

            for (index in 0 ..< size) {
                val digits = HexByByte[bytes[index].toInt() and 255]
                chars[offset++] = (digits ushr 16).toChar()
                chars[offset++] = digits.toChar()
            }

            return JsonPrimitive(chars.concatToString(endIndex = offset))
        }

        private fun nativeMysqlType(type: Int, binary: Boolean, flags: UInt): MysqlType = when (type) {
            0, 246 -> MysqlType.DECIMAL
            1 -> MysqlType.TINYINT
            2 -> MysqlType.SMALLINT
            3 -> MysqlType.INT
            4 -> MysqlType.FLOAT
            5 -> MysqlType.DOUBLE
            6 -> MysqlType.NULL
            7, 17 -> MysqlType.TIMESTAMP
            8 -> MysqlType.BIGINT
            9 -> MysqlType.MEDIUMINT
            10, 14 -> MysqlType.DATE
            11, 19 -> MysqlType.TIME
            12, 18 -> MysqlType.DATETIME
            13 -> MysqlType.YEAR
            15, 253 -> if (binary) MysqlType.VARBINARY else MysqlType.VARCHAR
            16 -> MysqlType.BIT
            244 -> MysqlType.BOOLEAN
            245 -> MysqlType.JSON
            247 -> MysqlType.ENUM
            248 -> MysqlType.SET
            in 249 .. 252 -> if (binary) MysqlType.BLOB else MysqlType.TEXT
            254 -> when {
                flags and 256u != 0u -> MysqlType.ENUM
                flags and 2048u != 0u -> MysqlType.SET
                binary -> MysqlType.BINARY
                else -> MysqlType.CHAR
            }
            255 -> MysqlType.GEOMETRY
            else -> MysqlType.UNKNOWN
        }

        private val mysqlInitialized by lazy {
            if (cm_initialize() != 0) throw MysqlException.Driver("Could not initialize the bundled MariaDB Connector/C")
        }

        private fun connect(options: MysqlConfig): COpaquePointer {
            mysqlInitialized

            val handle = cm_init() ?: throw MysqlException.Connection("Could not allocate a MySQL connection")

            return throwClean({
                val tls = when (options.tls) {
                    MysqlTLSMode.DISABLED -> 0
                    MysqlTLSMode.REQUIRED -> 1
                    MysqlTLSMode.VERIFY_IDENTITY -> 2
                }

                if (cm_configure(handle, options.connectTimeout.mysqlSeconds().toUInt(), options.commandTimeout.mysqlSeconds().toUInt(), tls, options.caFile) != 0 ||
                    cm_connect(handle, options.host, options.port.toUInt(), options.username, options.password, options.name) != 0) {
                    val state = cm_state(handle)?.toKString()
                    val code = cm_errno(handle).toInt()
                    throw MysqlException.Connection("MySQL connection setup failed (code $code, SQLSTATE $state)", nativeCode = code, sqlState = state)
                }

                if (tls != 0 && cm_tls_active(handle) == 0) throw MysqlException.Connection("MySQL server did not negotiate TLS")

                handle
            }) {
                cm_close(handle)
            }
        }
    }

    private class PreparedStatement(val sql: String, val handle: COpaquePointer, val parameterCount: ULong) {
        var result: ResultColumns? = null

        fun close() {
            cm_free(result?.snapshot)
            cm_stmt_close(handle)
        }
    }

    private class ResultColumns(val snapshot: cm_metadata_handle?, val raw: List<MysqlRowDecoder.Column>) {
        val usesBinary = raw.any { it.kind == Kind.BYTES }
        val usesBytes = usesBinary || raw.any { it.kind == Kind.TEXT }
        var boundBuffers: ResultBuffers? = null

        private var decoder = MysqlRowDecoder.Raw
        private var columns = raw

        fun forDecoder(decoder: MysqlRowDecoder): List<MysqlRowDecoder.Column> {
            if (decoder === MysqlRowDecoder.Raw) return raw

            if (this.decoder !== decoder) {
                columns = raw.map { decoder.column(it.name, it.type, it.unsigned) }
                this.decoder = decoder
            }

            return columns
        }
    }

    private class ResultBuffers(val capacity: Int) {
        val bind: cm_bind_handle = cm_binds(capacity.toUInt()) ?: throw MysqlException.Driver("Could not allocate MySQL result bindings")

        val cells: cm_cell_handle = cm_cells(capacity.toUInt()) ?: run {
            cm_free(bind)
            throw MysqlException.Driver("Could not allocate MySQL result buffers")
        }

        fun close() {
            cm_free(bind)
            cm_free(cells)
        }
    }

    private class ParameterBuffers(val capacity: Int) {
        val bindings = cm_binds(capacity.toUInt()) ?: throw MysqlException.Driver("Could not allocate MySQL parameter bindings")

        private val arguments = cm_arguments(capacity.toUInt()) ?: run {
            cm_free(bindings)
            throw MysqlException.Driver("Could not allocate MySQL parameter values")
        }

        private val pins = arrayOfNulls<Pinned<ByteArray>>(capacity)

        private var pinned = 0

        private fun bindBytes(index: UInt, type: Int, bytes: ByteArray) {
            val address = if (bytes.isEmpty()) null else {
                val pin = bytes.pin()
                pins[pinned++] = pin
                pin.addressOf(0)
            }
            cm_bind_parameter(bindings, index, type, address, bytes.size.convert(), 0)
        }

        fun bind(index: UInt, parameter: MysqlParameter) {
            when (parameter) {
                MysqlParameter.Null -> cm_bind_parameter(bindings, index, 6, null, 0.convert(), 0)
                is MysqlParameter.Text -> bindBytes(index, 254, parameter.bytes)
                is MysqlParameter.Binary -> bindBytes(index, 252, parameter.bytes)
                is MysqlParameter.Signed -> cm_bind_integer(bindings, arguments, index, parameter.value.toULong(), 0)
                is MysqlParameter.Unsigned -> cm_bind_integer(bindings, arguments, index, parameter.value, 1)
                is MysqlParameter.Floating -> cm_bind_double(bindings, arguments, index, parameter.value)
            }
        }

        fun unpin() {
            while (pinned > 0) {
                val index = --pinned
                pins[index]?.unpin()
                pins[index] = null
            }
        }

        fun close() {
            cm_free(bindings)
            cm_free(arguments)
        }
    }

    private val statements = LinkedHashMap<String, PreparedStatement>()
    private var mostRecent: PreparedStatement? = null
    private var pendingStatement: PreparedStatement? = null
    private var cachedResultBuffers: ResultBuffers? = null
    private var cachedParameterBuffers: ParameterBuffers? = null
    private var resultBytes: ByteArray? = null
    private var hexResultChars: CharArray? = null

    actual fun command(@Language("SQL") sql: String): MysqlExecutionResult {
        val bytes = when (sql) {
            "START TRANSACTION" -> SQLStartTransaction
            "START TRANSACTION READ ONLY" -> SQLStartReadOnlyTransaction
            "COMMIT" -> SQLCommit
            "ROLLBACK" -> SQLRollback
            else -> {
                require(sql.isNotBlank() && '\u0000' !in sql)
                sql.encodeToByteArray()
            }
        }

        val status = bytes.usePinned { cm_command(handle, it.addressOf(0), bytes.size.convert()) }

        return when (status) {
            CM_COMMAND_OK -> execution(cm_command_affected(handle), cm_command_id(handle))
            CM_COMMAND_ROWS -> throw MysqlException.Driver("MySQL statement produced a result set")
            CM_COMMAND_MULTIPLE -> throw MysqlException.Driver("Multiple MySQL result sets are unsupported")
            else -> fail(cm_errno(handle).toInt(), cm_state(handle)?.toKString(), cm_error(handle)?.toKString())
        }
    }

    actual fun run(@Language("SQL") sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse = runStatement(sql, parameters, mode)

    actual fun executeStatement(@Language("SQL") sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse = if (mode == MysqlResultMode.EXECUTION && parameters.isEmpty()) MysqlResponse.Execution(command(sql)) else run(sql, parameters, mode)

    actual fun close() {
        cm_close(handle)
        mostRecent?.close()
        mostRecent = null

        for (statement in statements.values) statement.close()

        pendingStatement?.close()
        statements.clear()
        pendingStatement = null
        cachedResultBuffers?.close()
        cachedResultBuffers = null
        cachedParameterBuffers?.close()
        cachedParameterBuffers = null
        resultBytes = null
        hexResultChars = null
    }

    private fun COpaquePointer.check(status: Int) {
        if (status == 0) return

        fail(cm_stmt_errno(this).toInt(), cm_stmt_state(this)?.toKString(), cm_stmt_error(this)?.toKString())
    }

    private fun execution(affected: ULong, id: ULong): MysqlExecutionResult {
        if (affected > Long.MAX_VALUE.toULong()) throw MysqlException.Driver("MySQL affected-row count is out of range")

        return MysqlExecutionResult(affected.toLong(), id.takeUnless { it == 0UL })
    }

    private fun fail(code: Int, state: String?, message: String?): Nothing {
        if (code in 2000 .. 2999 || state?.startsWith("08") == true || code == 0) {
            throw MysqlException.Connection("MySQL statement failed at the driver (code $code, SQLSTATE $state)", nativeCode = code, sqlState = state)
        }
        throw MysqlException.Server(code, state, message ?: "MySQL statement failed")
    }

    private fun prepare(@Language("SQL") sql: String): PreparedStatement {
        require(sql.isNotBlank() && '\u0000' !in sql)

        val statement = cm_statement(handle) ?: throw MysqlException.Connection("Could not allocate a MySQL statement")

        return throwClean({
            val bytes = sql.encodeToByteArray()
            bytes.usePinned { statement.check(cm_prepare(statement, it.addressOf(0), bytes.size.convert())) }
            PreparedStatement(sql, statement, cm_parameter_count(statement).toULong())
        }) {
            cm_stmt_close(statement)
        }
    }

    private fun parameterBuffers(count: Int): ParameterBuffers {
        val cached = cachedParameterBuffers
        if (cached != null && cached.capacity >= count) return cached

        if (count > MAX_CACHED_PARAMETERS) return ParameterBuffers(count)

        val capacity = maxOf(count, (cached?.capacity ?: 4) * 2).coerceAtMost(MAX_CACHED_PARAMETERS)
        val buffers = ParameterBuffers(capacity)
        cachedParameterBuffers = buffers
        cached?.close()
        return buffers
    }

    private fun resultBuffers(count: Int): ResultBuffers {
        val cached = cachedResultBuffers
        if (cached != null && cached.capacity >= count) return cached

        if (count > MAX_CACHED_RESULT_COLUMNS) return ResultBuffers(count)

        val capacity = maxOf(count, (cached?.capacity ?: 8) * 2).coerceAtMost(MAX_CACHED_RESULT_COLUMNS)
        val buffers = ResultBuffers(capacity)
        cachedResultBuffers = buffers
        cached?.close()
        return buffers
    }

    private fun resultColumns(prepared: PreparedStatement, count: Int): ResultColumns {
        val metadata = cm_result_fields(prepared.handle) ?: throw MysqlException.Driver("MySQL result metadata is missing")

        val cached = prepared.result
        if (cached?.snapshot != null && cached.raw.size == count && cm_same_metadata(cached.snapshot, metadata, count.toUInt()) != 0) return cached

        val columns = List(count) { index ->
            val field = cm_column(metadata, index.toUInt()) ?: throw MysqlException.Driver("MySQL column metadata is missing")

            val flags = cm_column_flags(field)
            val type = nativeMysqlType(cm_column_type(field), cm_column_charset(field) == 63u, flags)

            MysqlRowDecoder.Raw.column(
                cm_column_name(field)?.toKString() ?: "",
                if (type == MysqlType.TINYINT && cm_column_length(field).toULong() == 1UL) MysqlType.BOOLEAN else type,
                flags and 32u != 0u,
            )
        }

        val snapshot = if (count <= MAX_CACHED_RESULT_COLUMNS) cm_capture_metadata(metadata, count.toUInt()) else null
        val result = ResultColumns(snapshot, columns)
        cm_free(cached?.snapshot)
        prepared.result = result
        return result
    }

    private fun fetch(prepared: PreparedStatement, count: Int, mode: MysqlResultMode): MysqlResponse {
        val statement = prepared.handle
        val buffers = resultBuffers(count)
        val cells = buffers.cells
        var pinnedBytes: Pinned<ByteArray>? = null

        return cleaning({
            val result = resultColumns(prepared, count)
            val columns = result.forDecoder(mode.decoder)

            if (result.boundBuffers !== buffers || cm_has_bound_columns(statement, cells) == 0) {
                for (index in columns.indices) {
                    val column = columns[index]
                    val bufferType = when (column.kind) {
                        Kind.BOOLEAN, Kind.INTEGER, Kind.UNSIGNED_BIGINT -> 8 // MYSQL_TYPE_LONGLONG
                        Kind.FLOAT -> 4 // MYSQL_TYPE_FLOAT
                        Kind.DOUBLE -> 5 // MYSQL_TYPE_DOUBLE
                        Kind.BIT, Kind.BYTES -> 252 // MYSQL_TYPE_BLOB
                        Kind.TEXT -> 254 // MYSQL_TYPE_STRING
                    }
                    cm_bind_cell(buffers.bind, cells, index.toUInt(), bufferType, if (column.unsigned) 1 else 0)
                }

                statement.check(cm_bind_columns(statement, buffers.bind))
                result.boundBuffers = buffers
            }

            val scratch = if (result.usesBytes) resultBytes ?: ByteArray(RESULT_BYTES_CAPACITY).also { resultBytes = it } else null
            val hex = if (result.usesBinary) hexResultChars ?: CharArray(RESULT_BYTES_CAPACITY * 2).also { hexResultChars = it } else null

            pinnedBytes = scratch?.pin()

            val scratchAddress = pinnedBytes?.addressOf(0)?.reinterpret<UByteVar>()
            var remaining = options.maxResultBytes
            var truncated = false

            MysqlRowDecoder.read(mode, options.maxRows, columns, next = {
                val status = cm_fetch(statement)
                truncated = status == 101
                if (status != 100 && !truncated) statement.check(status)
                status != 100
            }) cell@{ index, column ->
                val i = index.toUInt()
                val info = cm_cell_info(cells, i)

                if (info == -1L) return@cell JsonNull

                if (info < 0) throw MysqlException.ResultLimit()

                val kind = column.kind

                if (truncated && kind != Kind.TEXT && kind != Kind.BYTES && info and 1L != 0L) {
                    throw MysqlException.Driver("MySQL result column ${column.name} could not be read without truncation")
                }

                val scalar = when (kind) {
                    Kind.BOOLEAN -> {
                        if (--remaining < 0) throw MysqlException.ResultLimit()
                        return@cell column.boolean(cm_integer(cells, i) != 0UL)
                    }
                    Kind.INTEGER -> {
                        val value = cm_integer(cells, i).toLong()
                        if (value >= 0 && value < SmallIntegers.size) SmallIntegers[value.toInt()] else JsonPrimitive(value)
                    }
                    Kind.UNSIGNED_BIGINT -> {
                        val value = cm_integer(cells, i)
                        if (value < SmallIntegers.size.toULong()) SmallIntegers[value.toInt()] else MysqlRowDecoder.unsigned(value)
                    }
                    Kind.FLOAT -> JsonPrimitive(cm_float(cells, i))
                    Kind.DOUBLE -> JsonPrimitive(cm_double(cells, i))
                    Kind.BIT, Kind.BYTES, Kind.TEXT -> {
                        val size = (info ushr 1).toInt()
                        if (size > remaining) throw MysqlException.ResultLimit()

                        remaining -= size
                        if (kind == Kind.BIT) return@cell column.boolean(cm_bit(cells, i) != 0)

                        val bytes = if (scratch != null && size <= scratch.size) scratch else ByteArray(size)

                        if (size != 0) {
                            val copied = if (bytes === scratch) cm_copy(statement, cells, i, checkNotNull(scratchAddress), size.convert())
                            else bytes.usePinned {
                                cm_copy(statement, cells, i, it.addressOf(0).reinterpret(), size.convert())
                            }
                            statement.check(copied)
                        }

                        return@cell if (kind == Kind.TEXT) {
                            column.text(bytes.decodeToString(endIndex = size))
                        }
                        else if (bytes === scratch && hex != null) {
                            mysqlJsonHex(bytes, size, hex)
                        }
                        else MysqlRowDecoder.bytes(bytes, size)
                    }
                }

                remaining -= scalar.content.length
                if (remaining < 0) throw MysqlException.ResultLimit()

                column.number(scalar)
            }
        }) {
            pinnedBytes?.unpin()
            cm_free_rows(statement)
            if (buffers !== cachedResultBuffers) buffers.close()
        }
    }

    private fun runStatement(@Language("SQL") sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse {
        val recent = mostRecent
        val prepared = if (recent != null && recent.sql == sql) recent else statements.remove(sql) ?: prepare(sql)
        val statement = prepared.handle
        var reusable = false

        return cleaning({
            require(prepared.parameterCount == parameters.size.toULong()) { "MySQL parameter count mismatch" }

            val columns = if (parameters.isEmpty()) cm_execute(statement, null) else {
                val buffers = parameterBuffers(parameters.size)

                cleaning({
                    parameters.forEachIndexed { index, parameter -> buffers.bind(index.toUInt(), parameter) }
                    cm_execute(statement, buffers.bindings)
                }) {
                    buffers.unpin()
                    if (buffers !== cachedParameterBuffers) buffers.close()
                }
            }

            if (columns < 0) statement.check(columns)

            val response = if (columns == 0) {
                MysqlResponse.Execution(execution(cm_affected(statement), cm_insert_id(statement)))
            }
            else fetch(prepared, columns, mode)

            if (cm_more_results(statement) != 0) {
                pendingStatement = prepared
                throw MysqlException.Driver("Multiple MySQL result sets are unsupported")
            }

            reusable = sql.length <= MAX_CACHED_SQL_LENGTH
            response
        }) {
            if (reusable) {
                if (recent !== prepared) {
                    recent?.let { statements[it.sql] = it }
                    mostRecent = prepared

                    if (statements.size == MAX_CACHED_STATEMENTS) {
                        val eldest = statements.entries.iterator()
                        eldest.next().value.close()
                        eldest.remove()
                    }
                }
            }
            else {
                if (recent === prepared) mostRecent = null
                if (pendingStatement !== prepared) prepared.close()
            }
        }
    }
}
