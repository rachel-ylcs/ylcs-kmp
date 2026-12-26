package love.yinlin.cs.mysql

import kotlinx.coroutines.runBlocking
import kotlin.test.Test

class MysqlDesktopTest {
    @Test
    fun readOnlySchemaFixture() = runBlocking {
        val host = System.getenv("RACHEL_MYSQL_TEST_HOST") ?: return@runBlocking
        System.setProperty("mariadb.logging.disable", "true")
        verifyMysqlSchemaFixture(MysqlClientOptions(
            database = "rachel_test",
            host = host,
            port = System.getenv("RACHEL_MYSQL_TEST_PORT")?.toInt() ?: 3306,
            username = checkNotNull(System.getenv("RACHEL_MYSQL_TEST_USER")),
            password = System.getenv("RACHEL_MYSQL_TEST_PASSWORD").orEmpty(),
            tls = MysqlTlsMode.REQUIRED,
        ), localWrites = System.getenv("RACHEL_MYSQL_TEST_LOCAL_WRITES") == "1")
        println("MySQL fixture verified")
    }
}
