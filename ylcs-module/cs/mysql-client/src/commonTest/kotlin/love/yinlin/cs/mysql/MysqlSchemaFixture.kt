package love.yinlin.cs.mysql

internal suspend fun verifyMysqlSchemaFixture(options: MysqlClientOptions, localWrites: Boolean = false) {
    check(options.database == "rachel_test") { "MySQL integration fixture must use rachel_test" }
    check(!localWrites || options.host == "127.0.0.1" && options.port == 13316 && options.username == "mysql_fixture") {
        "Synthetic write cases must use the isolated loopback fixture"
    }
    var phase = "connect"
    try {
        val client = MysqlClient.connect(options)
        try {
            phase = "start read-only transaction"
            client.transaction(readOnly = true) {
                phase = "validate schema"
                check(query("SELECT DATABASE()").rows.single().text(0) == "rachel_test") { "Unexpected fixture schema" }
                phase = "read fixture table"
                val fixture = query("SELECT * FROM `rachel_test`.`test` LIMIT 1")
                check(fixture.columns.size > 1) { "Fixture did not return typed columns" }
                check(fixture.rows.isNotEmpty()) { "Fixture test table has no rows" }
                if (localWrites) {
                    val row = fixture.rows.single()
                    val names = fixture.columns.map { it.name }
                    check(row.text(names.indexOf("big_col")) == ULong.MAX_VALUE.toString()) { "Unsigned BIGINT was truncated" }
                    check(row.bytes(names.indexOf("blob_col"))?.size == 2000) { "Truncated binary column was not recovered" }
                    check(row.text(names.indexOf("text_col"))?.length == 1500) { "Truncated text column was not recovered" }
                }
                val bytes = byteArrayOf(0, -1, 13, 10)
                phase = "check statement parameters"
                val bound = query("SELECT CAST(? AS SIGNED), ?, CAST(? AS BINARY), ?", 47L, "银临茶舍", bytes, null).rows.single()
                check(bound.text(0) == "47" && bound.text(1) == "银临茶舍") { "MySQL text or number binding failed" }
                check(bound.bytes(2)?.contentEquals(bytes) == true && bound[3] == null) { "MySQL binary or null binding failed" }
                phase = "check decimal precision"
                check(query("SELECT CAST('123.4500' AS DECIMAL(12,4))").rows.single().text(0) == "123.4500") { "MySQL decimal precision was lost" }
                phase = "commit read-only transaction"
            }
            if (localWrites) {
                phase = "check generated keys and duplicate handling"
                client.transaction {
                    execute("CREATE TEMPORARY TABLE mysql_client_generated_fixture (id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY, value_text VARCHAR(32) UNIQUE)")
                    val result = execute("INSERT INTO mysql_client_generated_fixture(value_text) VALUES (?)", "synthetic")
                    check(result.affectedRows == 1L && result.lastInsertId == 1UL) { "MySQL generated key or affected rows did not match" }
                    var duplicate = false
                    try {
                        execute("INSERT INTO mysql_client_generated_fixture(value_text) VALUES (?)", "synthetic")
                    } catch (error: MysqlServerException) {
                        duplicate = error.isDuplicateKey && error.sqlState == "23000"
                    }
                    check(duplicate) { "MySQL duplicate-key metadata did not match" }
                    check(query("SELECT value_text FROM mysql_client_generated_fixture WHERE id = ?", 1UL).rows.single().text(0) == "synthetic")
                    execute("DROP TEMPORARY TABLE mysql_client_generated_fixture")
                }
            }
        } finally {
            client.close()
        }
    } catch (failure: Throwable) {
        // Driver exception messages may include usernames, endpoints, or values. Keep fixture reporting redacted.
        val kind = failure::class.simpleName
        val code = when (failure) {
            is MysqlServerException -> " (code ${failure.nativeCode}, SQLSTATE ${failure.sqlState})"
            is MysqlConnectionException -> " (code ${failure.nativeCode}, SQLSTATE ${failure.sqlState})"
            else -> ""
        }
        throw IllegalStateException("MySQL read-only fixture failed during $phase: $kind$code")
    }
}
