package love.yinlin.cs.mysql

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import love.yinlin.coroutines.ioContext
import love.yinlin.serialization.custom.ByteArraySerializer
import love.yinlin.serialization.String
import love.yinlin.serialization.parseJsonValue
import love.yinlin.serialization.to
import love.yinlin.serialization.toJson
import platform.posix.getenv
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds

class MysqlWindowsTest {
    @OptIn(ExperimentalForeignApi::class)
    @Test
    fun readOnlySchemaFixture() = runBlocking {
        val host = getenv("RACHEL_MYSQL_TEST_HOST")?.toKString() ?: return@runBlocking
        verifyMysqlSchemaFixture(MysqlConfig(
            name = getenv("RACHEL_MYSQL_TEST_DATABASE")?.toKString() ?: "rachel_test",
            host = host,
            port = getenv("RACHEL_MYSQL_TEST_PORT")?.toKString()?.toInt() ?: 3306,
            username = checkNotNull(getenv("RACHEL_MYSQL_TEST_USER")?.toKString()),
            password = getenv("RACHEL_MYSQL_TEST_PASSWORD")?.toKString().orEmpty(),
            tls = MysqlTLSMode.REQUIRED,
        ), localWrites = getenv("RACHEL_MYSQL_TEST_LOCAL_WRITES")?.toKString() == "1")
        println("MySQL fixture verified")
    }

    @Test
    fun readsServiceConfig() {
        val config = """{"name":"rachel_test","timezone":"+0830","maxPoolSize":4,"idleTimeout":"PT1.234S","maxLifetime":"PT5.678S"}"""
            .parseJsonValue<MysqlConfig>()
        assertEquals("rachel_test", config.name)
        assertEquals("+08:30", config.timezone?.id)
        assertEquals("+08:30", config.sessionTimeZoneOffset)
        assertEquals(4, config.maxPoolSize)
        assertEquals(1234L, config.idleTimeout.inWholeMilliseconds)
        assertEquals(5678L, config.maxLifetime.inWholeMilliseconds)
        val copy = config.copy(name = "rachel_copy", maxPoolSize = 8)
        val encoded = copy.toJson() as JsonObject
        assertEquals(JsonPrimitive("rachel_copy"), encoded["name"])
        assertEquals(JsonPrimitive("+08:30"), encoded["timezone"])
        assertEquals(JsonPrimitive(8), encoded["maxPoolSize"])
        assertEquals(JsonPrimitive("PT1.234S"), encoded["idleTimeout"])
        assertEquals(JsonPrimitive("PT5.678S"), encoded["maxLifetime"])
        assertEquals(copy, encoded.to<MysqlConfig>())
        assertEquals(MysqlConfig(), "{}".parseJsonValue<MysqlConfig>())
        assertEquals(TimeZone.UTC, """{"timezone":"UTC"}""".parseJsonValue<MysqlConfig>().timezone)
        assertEquals(null, """{"timezone":null}""".parseJsonValue<MysqlConfig>().timezone)
    }

    @OptIn(ExperimentalForeignApi::class)
    @Test
    fun jsonCommandsWithLocalWrites() = runBlocking {
        val password = getenv("RACHEL_MYSQL_LOCAL_FIXTURE_PASSWORD")?.toKString() ?: return@runBlocking
        val options = MysqlConfig(
            name = "rachel_test",
            host = "127.0.0.1",
            port = 13316,
            username = "mysql_fixture",
            password = password,
            tls = MysqlTLSMode.REQUIRED,
            maxPoolSize = 1,
        )
        verifyMysqlSchemaFixture(options, localWrites = true)
        println("MySQL JSON write fixture verified")
        verifyResultBufferReuse(options)
        println("MySQL result buffer reuse verified")
        verifyPoolWaiters(options)
        println("MySQL pool timeout and cancellation verified")
        verifyPreparedStatementCache(options)
        println("MySQL native prepared statement cache verified")
    }

    @OptIn(ExperimentalForeignApi::class)
    @Test
    fun reusesPreparedStatementsAndEvictsTheLeastRecentlyUsed() = runBlocking {
        if (getenv("RACHEL_MYSQL_CACHE_TEST")?.toKString() != "1") return@runBlocking
        verifyPreparedStatementCache(MysqlConfig(
            name = "rachel",
            host = "127.0.0.1",
            port = 13316,
            username = "mysql_fixture",
            password = checkNotNull(getenv("RACHEL_MYSQL_PROBE_PASSWORD")?.toKString()),
            tls = MysqlTLSMode.DISABLED,
            maxPoolSize = 1,
        ))
        println("MySQL native prepared statement cache verified")
    }
}

private suspend fun verifyPreparedStatementCache(options: MysqlConfig) {
    val client = MysqlClient()
    client.open(options)
    try {
        client.transaction(readOnly = true) {
            val status = "SHOW SESSION STATUS LIKE 'Com_stmt_prepare'"
            val sql = "SELECT CAST(? AS SIGNED) AS cache_target FROM test LIMIT 1"
            val before = queryOne<JsonObject>(status)["Value"].String.toLong()
            repeat(8) { assertEquals(it.toString(), queryOne<JsonObject>(sql, [it])["cache_target"].String) }
            val after = queryOne<JsonObject>(status)["Value"].String.toLong()
            assertEquals(1L, after - before)

            val other = "SELECT CAST(? AS SIGNED) AS cache_other FROM test LIMIT 1"
            check(queryOneJson(other, [7])["cache_other"] == JsonPrimitive(7))
            val beforeAlternating = queryOne<JsonObject>(status)["Value"].String.toLong()
            repeat(8) {
                check(queryOneJson(sql, [it])["cache_target"] == JsonPrimitive(it))
                check(queryOneJson(other, [it])["cache_other"] == JsonPrimitive(it))
            }
            val afterAlternating = queryOne<JsonObject>(status)["Value"].String.toLong()
            assertEquals(beforeAlternating, afterAlternating)

            repeat(32) { index ->
                queryOne<JsonObject>("SELECT CAST(? AS SIGNED) AS cache_entry_$index FROM test LIMIT 1", [index])
            }
            val beforeReprepare = queryOne<JsonObject>(status)["Value"].String.toLong()
            assertEquals("42", queryOne<JsonObject>(sql, [42])["cache_target"].String)
            val afterReprepare = queryOne<JsonObject>(status)["Value"].String.toLong()
            assertEquals(1L, afterReprepare - beforeReprepare)
        }
    } finally {
        client.close()
    }
}

private suspend fun verifyPoolWaiters(options: MysqlConfig) = coroutineScope {
    val client = MysqlClient()
    client.open(options.copy(maxPoolSize = 1, acquireTimeout = 100.milliseconds))
    try {
        val held = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val sql = "SELECT CONNECTION_ID() AS connection_id"
        val borrower = async {
            client.transaction(readOnly = true) {
                val id = queryOneJson(sql)
                held.complete(Unit)
                release.await()
                id
            }
        }

        try {
            held.await()
            assertFailsWith<MysqlException.AcquireTimeout> { client.queryOneJson(sql) }
            val waiter = launch(ioContext, start = CoroutineStart.UNDISPATCHED) { client.queryOneJson(sql) }
            waiter.cancelAndJoin()
        } finally {
            release.complete(Unit)
        }

        val id = borrower.await()
        check(client.queryOneJson(sql) == id)
    } finally {
        client.close()
    }
}

private suspend fun verifyResultBufferReuse(options: MysqlConfig) {
    val client = MysqlClient()
    client.open(options)
    try {
        val table = "mysql_client_buffer_fixture"
        val query = "SELECT * FROM $table"
        val label = "茶".repeat(600) + '\u0000'
        val shortBytes = ByteArray(2048) { it.toByte() }
        val longBytes = ByteArray(5000) { (it * 3).toByte() }
        client.execute("CREATE TEMPORARY TABLE $table (label TEXT, payload BLOB)")
        client.executeAffect("INSERT INTO $table VALUES (?, ?)", [label, shortBytes])
        val first = client.queryOne<JsonObject>(query)
        check(first["label"] == JsonPrimitive(label) && first.getValue("payload").to(ByteArraySerializer).contentEquals(shortBytes))

        val widths: List<Int> = [40, 70]
        for (width in widths) {
            val columns = (0 ..< width).joinToString { "CAST(? AS SIGNED) AS c$it" }
            val args = Array<Any?>(width) { it }
            val row = client.queryOne<JsonObject>("SELECT $columns", MysqlParameters.of(*args))
            check(row.size == width && row["c${width - 1}"] == JsonPrimitive(width - 1))
        }
        check(client.queryOne<JsonObject>("SELECT NULL AS missing")["missing"] == JsonNull)

        client.executeAffect("UPDATE $table SET label = ?, payload = ?", ["17", longBytes])
        client.execute("ALTER TABLE $table MODIFY COLUMN label INT NOT NULL")
        val second = client.queryOne<JsonObject>(query)
        check(second.size == 2 && second["label"] == JsonPrimitive(17))
        check(second.getValue("payload").to(ByteArraySerializer).contentEquals(longBytes))
        check(first["label"] == JsonPrimitive(label) && first.getValue("payload").to(ByteArraySerializer).contentEquals(shortBytes))

        val sizes: List<Int> = [0, 1, 256, 257, 4096, 4097]
        for (size in sizes) {
            val expected = ByteArray(size) { (it * 3 - 1).toByte() }
            repeat(2) {
                val payload = client.queryOne<JsonObject>("SELECT CAST(? AS BINARY) AS payload", [expected]).getValue("payload")
                check(payload.String == ByteArraySerializer.encode(expected))
                check(client.queryOne<JsonObject>("SELECT REPEAT('x', 300) AS payload")["payload"] == JsonPrimitive("x".repeat(300)))
            }
        }
    } finally {
        client.close()
    }
}
