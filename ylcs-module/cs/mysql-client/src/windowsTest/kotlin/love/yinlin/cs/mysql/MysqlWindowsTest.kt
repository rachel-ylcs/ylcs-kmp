package love.yinlin.cs.mysql

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.runBlocking
import platform.posix.getenv
import kotlin.test.Test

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
}
