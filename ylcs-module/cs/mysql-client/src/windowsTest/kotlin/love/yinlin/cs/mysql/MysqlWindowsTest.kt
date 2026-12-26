package love.yinlin.cs.mysql

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.runBlocking
import platform.posix.getenv
import kotlin.test.Test
import kotlin.test.assertEquals

class MysqlWindowsTest {
    @OptIn(ExperimentalForeignApi::class)
    @Test
    fun readOnlySchemaFixture() = runBlocking {
        val host = getenv("RACHEL_MYSQL_TEST_HOST")?.toKString() ?: return@runBlocking
        verifyMysqlSchemaFixture(MysqlClientOptions(
            database = "rachel_test",
            host = host,
            port = getenv("RACHEL_MYSQL_TEST_PORT")?.toKString()?.toInt() ?: 3306,
            username = checkNotNull(getenv("RACHEL_MYSQL_TEST_USER")?.toKString()),
            password = getenv("RACHEL_MYSQL_TEST_PASSWORD")?.toKString().orEmpty(),
            tls = MysqlTlsMode.REQUIRED,
            nativeLibraryPath = getenv("RACHEL_MYSQL_TEST_LIBRARY")?.toKString(),
            nativePluginDirectory = getenv("RACHEL_MYSQL_TEST_PLUGINS")?.toKString(),
        ), localWrites = getenv("RACHEL_MYSQL_TEST_LOCAL_WRITES")?.toKString() == "1")
        println("MySQL fixture verified")
    }

    @OptIn(ExperimentalForeignApi::class)
    @Test
    fun reusesPreparedStatementsAndEvictsTheLeastRecentlyUsed() = runBlocking {
        if (getenv("RACHEL_MYSQL_CACHE_TEST")?.toKString() != "1") return@runBlocking
        val client = MysqlClient.connect(MysqlClientOptions(
            database = "rachel",
            host = "127.0.0.1",
            port = 13316,
            username = "mysql_fixture",
            password = checkNotNull(getenv("RACHEL_MYSQL_PROBE_PASSWORD")?.toKString()),
            tls = MysqlTlsMode.DISABLED,
            nativeLibraryPath = getenv("RACHEL_MYSQL_PROBE_LIBRARY")?.toKString(),
            nativePluginDirectory = getenv("RACHEL_MYSQL_PROBE_PLUGINS")?.toKString(),
            maxConnections = 1,
        ))
        try {
            client.transaction(readOnly = true) {
                val status = "SHOW SESSION STATUS LIKE 'Com_stmt_prepare'"
                val sql = "SELECT CAST(? AS SIGNED) AS cache_target FROM rachel.test LIMIT 1"
                val before = query(status).rows.single().text(1)!!.toLong()
                repeat(8) { assertEquals(it.toString(), query(sql, it).rows.single().text(0)) }
                val after = query(status).rows.single().text(1)!!.toLong()
                assertEquals(1L, after - before)

                repeat(32) { index ->
                    query("SELECT CAST(? AS SIGNED) AS cache_entry_$index FROM rachel.test LIMIT 1", index)
                }
                val beforeReprepare = query(status).rows.single().text(1)!!.toLong()
                assertEquals("42", query(sql, 42).rows.single().text(0))
                val afterReprepare = query(status).rows.single().text(1)!!.toLong()
                assertEquals(1L, afterReprepare - beforeReprepare)
            }
        } finally {
            client.close()
        }
        println("MySQL native prepared statement cache verified")
    }
}
