@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.cs.mysql

import kotlinx.cinterop.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import love.yinlin.cs.mysql.connector.*

internal actual val mysqlIoDispatcher get() = Dispatchers.IO

private val drivers = mutableMapOf<String?, CPointer<cm_driver>>()
private val driverLock = Mutex()

internal actual suspend fun openMysqlConnection(options: MysqlClientOptions): MysqlDriverConnection = withContext(mysqlIoDispatcher) {
    val driver = driverLock.withLock {
        drivers.getOrPut(options.nativeLibraryPath) {
            cm_load(options.nativeLibraryPath)
                ?: throw MysqlDriverException("Could not load MariaDB Connector/C 3.x (3.3 or later)")
        }
    }
    driver.onThread {
        val handle = cm_init(driver) ?: throw MysqlConnectionException("Could not allocate a MySQL connection")
        try {
            val tls = when (options.tls) {
                MysqlTlsMode.DISABLED -> 0
                MysqlTlsMode.REQUIRED -> 1
                MysqlTlsMode.VERIFY_IDENTITY -> 2
            }
            if (cm_configure(driver, handle, options.connectTimeout.mysqlSeconds().toUInt(), options.commandTimeout.mysqlSeconds().toUInt(), tls, options.caFile, options.nativePluginDirectory) != 0 ||
                cm_connect(driver, handle, options.host, options.port.toUInt(), options.username, options.password, options.database) != 0) {
                val state = cm_state(driver, handle)?.toKString()
                val code = cm_errno(driver, handle).toInt()
                throw MysqlConnectionException("MySQL connection setup failed (code $code, SQLSTATE $state)", nativeCode = code, sqlState = state)
            }
            if (tls != 0 && cm_tls_active(driver, handle) == 0) throw MysqlConnectionException("MySQL server did not negotiate TLS")
            val connection = NativeMysqlConnection(driver, handle, options)
            options.sessionTimeZone?.let { connection.runStatement("SET time_zone = ?", [MysqlParameter.Text(it.encodeToByteArray())]) }
            connection
        } catch (error: Throwable) {
            cm_close(driver, handle)
            throw error
        }
    }
}

private inline fun <T> CPointer<cm_driver>.onThread(block: () -> T): T {
    if (cm_thread_begin(this) != 0) throw MysqlConnectionException("Could not initialize a MariaDB driver thread")
    try {
        return block()
    } finally {
        cm_thread_finish(this)
    }
}

private class NativeMysqlConnection(
    private val driver: CPointer<cm_driver>,
    private val handle: COpaquePointer,
    private val options: MysqlClientOptions,
) : MysqlDriverConnection {
    private class PreparedStatement(val handle: COpaquePointer, val parameterCount: ULong)

    private val statements = LinkedHashMap<String, PreparedStatement>()
    private var pendingStatement: COpaquePointer? = null

    override fun command(sql: String): MysqlExecutionResult = driver.onThread {
        require(sql.isNotBlank() && '\u0000' !in sql)
        val bytes = sql.encodeToByteArray()
        val status = bytes.usePinned { cm_command(driver, handle, it.addressOf(0), bytes.size.convert()) }
        if (status != 0) fail(cm_errno(driver, handle).toInt(), cm_state(driver, handle)?.toKString(), cm_error(driver, handle)?.toKString())
        if (cm_command_columns(driver, handle) != 0u) throw MysqlException("MySQL statement produced a result set")
        if (cm_command_more(driver, handle) != 0) throw MysqlException("Multiple MySQL result sets are unsupported")
        execution(cm_command_affected(driver, handle), cm_command_id(driver, handle))
    }

    override fun run(sql: String, parameters: List<MysqlParameter>): MysqlResponse =
        driver.onThread { runStatement(sql, parameters) }

    override fun close() = driver.onThread {
        cm_close(driver, handle)
        for (statement in statements.values) cm_stmt_close(driver, statement.handle)
        pendingStatement?.let { cm_stmt_close(driver, it) }
        statements.clear()
        pendingStatement = null
    }

    fun runStatement(sql: String, parameters: List<MysqlParameter>): MysqlResponse = memScoped {
        require(sql.isNotBlank() && '\u0000' !in sql)
        val prepared = statements.remove(sql) ?: prepare(sql)
        val statement = prepared.handle
        val bindings = if (parameters.isEmpty()) null else cm_binds(parameters.size.toUInt())
        var reusable = false
        try {
            require(prepared.parameterCount == parameters.size.toULong()) { "MySQL parameter count mismatch" }
            if (parameters.isNotEmpty()) {
                val bound = bindings ?: throw MysqlDriverException("Could not allocate MySQL parameter buffers")
                parameters.forEachIndexed { index, parameter -> bind(bound, index.toUInt(), parameter) }
                statement.check(cm_bind_parameters(driver, statement, bound))
            }
            statement.check(cm_execute(driver, statement))
            val columns = cm_columns(driver, statement).toInt()
            val response = if (columns == 0) {
                MysqlResponse(null, execution(cm_affected(driver, statement), cm_insert_id(driver, statement)))
            }
            else MysqlResponse(fetch(statement, columns), MysqlExecutionResult(0, null))
            if (cm_more_results(driver, statement) != 0) {
                pendingStatement = statement
                throw MysqlException("Multiple MySQL result sets are unsupported")
            }
            reusable = sql.length <= 16_384
            response
        } finally {
            if (reusable) {
                if (statements.size == 32) {
                    val eldest = statements.entries.iterator()
                    cm_stmt_close(driver, eldest.next().value.handle)
                    eldest.remove()
                }
                statements[sql] = prepared
            }
            else if (pendingStatement != statement) cm_stmt_close(driver, statement)
            cm_free(bindings)
        }
    }

    private fun prepare(sql: String): PreparedStatement {
        val statement = cm_statement(driver, handle) ?: throw MysqlConnectionException("Could not allocate a MySQL statement")
        try {
            val bytes = sql.encodeToByteArray()
            bytes.usePinned { statement.check(cm_prepare(driver, statement, it.addressOf(0), bytes.size.convert())) }
            return PreparedStatement(statement, cm_parameter_count(driver, statement).toULong())
        } catch (error: Throwable) {
            cm_stmt_close(driver, statement)
            throw error
        }
    }

    private fun MemScope.bind(bindings: CPointer<cm_bind>, index: UInt, parameter: MysqlParameter) {
        when (parameter) {
            MysqlParameter.Null -> cm_bind_parameter(bindings, index, 6, null, 0.convert(), 0)
            is MysqlParameter.Text -> bindBytes(bindings, index, 254, parameter.bytes)
            is MysqlParameter.Binary -> bindBytes(bindings, index, 252, parameter.bytes)
            is MysqlParameter.Signed -> {
                val value = alloc<LongVar> { this.value = parameter.value }
                cm_bind_parameter(bindings, index, 8, value.ptr, 8.convert(), 0)
            }
            is MysqlParameter.Unsigned -> {
                val value = alloc<ULongVar> { this.value = parameter.value }
                cm_bind_parameter(bindings, index, 8, value.ptr, 8.convert(), 1)
            }
            is MysqlParameter.Floating -> {
                val value = alloc<DoubleVar> { this.value = parameter.value }
                cm_bind_parameter(bindings, index, 5, value.ptr, 8.convert(), 0)
            }
        }
    }

    private fun MemScope.bindBytes(bindings: CPointer<cm_bind>, index: UInt, type: Int, bytes: ByteArray) {
        val value = allocArray<ByteVar>(maxOf(1, bytes.size))
        for (i in bytes.indices) value[i] = bytes[i]
        cm_bind_parameter(bindings, index, type, value, bytes.size.convert(), 0)
    }

    private fun fetch(statement: COpaquePointer, count: Int): MysqlResultSet {
        val metadata = cm_metadata(driver, statement) ?: throw MysqlException("MySQL result metadata is missing")
        val bind = cm_binds(count.toUInt())
        val cells = cm_cells(count.toUInt())
        try {
            if (bind == null || cells == null) throw MysqlDriverException("Could not allocate MySQL result buffers")
            val columns = List(count) { index ->
                val i = index.toUInt()
                val field = cm_column(driver, metadata, i) ?: throw MysqlException("MySQL column metadata is missing")
                val column = MysqlColumn(
                    cm_column_name(field)?.toKString() ?: "",
                    nativeMysqlType(cm_column_type(field), cm_column_charset(field) == 63u, cm_column_flags(field)),
                    cm_column_flags(field) and 32u != 0u,
                )
                cm_bind_cell(bind, cells, i, if (column.binary) 252 else 254)
                column
            }
            statement.check(cm_bind_columns(driver, statement, bind))
            val rows = mutableListOf<MysqlRow>()
            var remaining = options.maxResultBytes
            while (true) {
                val status = cm_fetch(driver, statement)
                if (status == 100) break
                if (status != 101) statement.check(status)
                if (rows.size == options.maxRows) throw MysqlResultLimitException()
                val values = List(count) { index ->
                    val i = index.toUInt()
                    if (cm_null(cells, i) != 0) null
                    else {
                        val length = cm_size(cells, i).toULong()
                        if (length > remaining.toULong() || length > Int.MAX_VALUE.toULong()) throw MysqlResultLimitException()
                        val bytes = ByteArray(length.toInt())
                        if (bytes.isNotEmpty()) {
                            bytes.usePinned {
                                statement.check(cm_copy(driver, statement, bind, cells, i, it.addressOf(0).reinterpret(), length.convert()))
                            }
                        }
                        remaining -= bytes.size
                        if (columns[index].binary) MysqlValue.Binary(bytes) else MysqlValue.Text(bytes.decodeToString())
                    }
                }
                rows.add(MysqlRow(columns, values))
            }
            return MysqlResultSet(columns, rows)
        } finally {
            cm_free_rows(driver, statement)
            cm_free_metadata(driver, metadata)
            cm_free(bind)
            cm_free(cells)
        }
    }

    private fun COpaquePointer.check(status: Int) {
        if (status == 0) return
        fail(cm_stmt_errno(driver, this).toInt(), cm_stmt_state(driver, this)?.toKString(), cm_stmt_error(driver, this)?.toKString())
    }

    private fun execution(affected: ULong, id: ULong): MysqlExecutionResult {
        if (affected > Long.MAX_VALUE.toULong()) throw MysqlException("MySQL affected-row count is out of range")
        return MysqlExecutionResult(affected.toLong(), id.takeUnless { it == 0UL })
    }

    private fun fail(code: Int, state: String?, message: String?): Nothing {
        if (code in 2000 .. 2999 || state?.startsWith("08") == true || code == 0) {
            throw MysqlConnectionException("MySQL statement failed at the driver (code $code, SQLSTATE $state)", nativeCode = code, sqlState = state)
        }
        throw MysqlServerException(code, state, message ?: "MySQL statement failed")
    }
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
