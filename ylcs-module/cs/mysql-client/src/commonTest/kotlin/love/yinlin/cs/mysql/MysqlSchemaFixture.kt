package love.yinlin.cs.mysql

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import love.yinlin.serialization.custom.ByteArraySerializer
import love.yinlin.serialization.String
import love.yinlin.serialization.to
import kotlin.test.assertFailsWith

@Serializable
private data class TypedFixtureRow(@SerialName("n") val number: Int, val label: String?)

@Serializable
private data class RequiredFixtureLabel(val label: String)

internal suspend fun verifyMysqlSchemaFixture(options: MysqlConfig, localWrites: Boolean = false) {
    check(options.name == "rachel_test" || options.name == "rachel") { "Unexpected MySQL fixture database" }
    check(!localWrites || options.name == "rachel_test" && options.host == "127.0.0.1" && options.port == 13316 && options.username == "mysql_fixture") {
        "Synthetic write cases must use the isolated loopback fixture"
    }
    var phase = "connect"
    try {
        val client = MysqlClient.connect(options)
        try {
            phase = "start read-only transaction"
            client.transaction(readOnly = true) {
                phase = "validate schema"
                check(throwQuerySQLSingle("SELECT DATABASE() AS db")["db"].String == options.name) { "Unexpected fixture schema" }
                phase = "read fixture table"
                val row = throwQuerySQLSingle("SELECT * FROM test LIMIT 1")
                check(row.size > 1) { "Fixture did not return typed columns" }
                check(throwQuerySQL("SELECT * FROM test LIMIT 1").single() == row) { "Array and single-row JSON differ" }
                check(querySQLSingle("SELECT * FROM test LIMIT 0") == null) { "Empty result did not return null" }
                check(querySQLSingle("SELECT 1 AS n UNION ALL SELECT 2") == null) { "Multiple rows did not return null" }
                phase = "check column labels across rows"
                val from = "FROM (SELECT 1 AS n UNION ALL SELECT 2) AS fixture ORDER BY n"
                val rows = throwQuerySQL("SELECT n + 10 AS same, NULL AS missing $from")
                check(rows.size == 2 && rows == throwQuerySQL("SELECT n AS same, NULL AS missing, n + 10 AS same $from"))
                for (i in rows.indices) {
                    val actual = rows[i] as JsonObject
                    val expected = JsonObject(linkedMapOf("same" to JsonPrimitive(i + 11), "missing" to JsonNull))
                    check(actual == expected && expected == actual && actual.hashCode() == expected.hashCode())
                    check(actual.toString() == expected.toString() && actual.entries == expected.entries)
                    check(actual.keys.toList() == expected.keys.toList() && actual.values.toList() == expected.values.toList())
                }
                val fourColumns = throwQuerySQL("SELECT n AS a, n + 1 AS b, 'x' AS c, NULL AS d $from")[1] as JsonObject
                val fiveColumns = throwQuerySQL("SELECT n AS a, n + 1 AS b, 'x' AS c, NULL AS d, n * 2 AS e $from")[1] as JsonObject
                val expectedColumns = linkedMapOf("a" to JsonPrimitive(2), "b" to JsonPrimitive(3), "c" to JsonPrimitive("x"), "d" to JsonNull)
                check(fourColumns == JsonObject(expectedColumns))
                check(fiveColumns == JsonObject(expectedColumns + ("e" to JsonPrimitive(4))))
                if (localWrites) {
                    phase = "check native column types"
                    check(row["tiny_col"] == JsonPrimitive(-3) && row["small_col"] == JsonPrimitive(32))
                    check(row["medium_col"] == JsonPrimitive(314) && row["int_col"] == JsonPrimitive(31415))
                    val unsigned = row["big_col"] as JsonPrimitive
                    check(!unsigned.isString && unsigned.content == ULong.MAX_VALUE.toString()) { "Unsigned BIGINT was truncated" }
                    check(row["flt_col"] == JsonPrimitive(1.125f) && row["dbl_col"] == JsonPrimitive(1.2345))
                    check(row["year_col"] == JsonPrimitive(2026) && row["null_col"] == JsonNull)
                    check(row["bit_col"] == JsonPrimitive(true))
                    check(row.getValue("blob_col").to(ByteArraySerializer).size == 2000) { "Truncated binary column was not recovered" }
                    check(row["text_col"].String.length == 1500) { "Truncated text column was not recovered" }
                    check((row["json_col"] as? JsonObject)?.get("n") == JsonPrimitive(42)) { "JSON column was not decoded" }
                }
                val bytes = byteArrayOf(0, -1, 13, 10)
                phase = "check statement parameters"
                val message = "银临茶舍🍵\u0000茶"
                val bound = throwQuerySQLSingle("SELECT CAST(? AS SIGNED) AS n, ? AS s, CAST(? AS BINARY) AS b, ? AS missing", Long.MIN_VALUE, message, bytes, null)
                check(bound["n"] == JsonPrimitive(Long.MIN_VALUE) && bound["s"] == JsonPrimitive(message)) { "MySQL text or number binding failed" }
                check(bound.getValue("b").to(ByteArraySerializer).contentEquals(bytes) && bound["missing"] == JsonNull) { "MySQL binary or null binding failed" }
                val empty = throwQuerySQLSingle("SELECT ? AS s, CAST(? AS BINARY) AS b", "", ByteArray(0))
                check(empty["s"] == JsonPrimitive("") && empty.getValue("b").to(ByteArraySerializer).isEmpty())
                phase = "check decimal precision"
                val decimal = throwQuerySQLSingle("SELECT CAST('123.4500' AS DECIMAL(12,4)) AS amount")["amount"] as JsonPrimitive
                check(!decimal.isString && decimal.content == "123.4500") { "MySQL decimal precision was lost" }
                phase = "check typed queries in a read-only transaction"
                verifyTypedQueries()
                phase = "commit read-only transaction"
            }
            phase = "check typed query outside a transaction"
            check(client.throwQueryOne<TypedFixtureRow>("SELECT CAST(? AS SIGNED) AS n, NULL AS label FROM test LIMIT 1", 47) ==
                TypedFixtureRow(47, null))
            if (localWrites) {
                phase = "check generated keys and duplicate handling"
                client.transaction {
                    val fixture = "mysql_client_generated_fixture"
                    check(!updateSQL("CREATE TEMPORARY TABLE $fixture (id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY, value_text VARCHAR(32) UNIQUE, enabled BOOLEAN, bits BIT(1))"))
                    val insert = "INSERT INTO $fixture(value_text, enabled, bits) VALUES (?, ?, b'1')"
                    check(throwInsertSQLGeneratedKey(insert, "synthetic", true) == 1L)
                    check(!throwInsertSQLDuplicateKey(insert, "synthetic", true))
                    check(throwInsertSQLDuplicateKey(insert, "second", false))
                    check(!updateSQL("UPDATE $fixture SET value_text = ? WHERE id = ?", "missing", 0))
                    val rows = throwQuerySQL("SELECT value_text, enabled, bits FROM $fixture ORDER BY id")
                    check(rows.size == 2)
                    val first = rows[0] as JsonObject
                    val second = rows[1] as JsonObject
                    check(first["value_text"].String == "synthetic")
                    check(first["enabled"] == JsonPrimitive(true) && second["enabled"] == JsonPrimitive(false))
                    check(first["bits"] == JsonPrimitive(true) && second["bits"] == JsonPrimitive(true))
                    check(deleteSQL("DELETE FROM $fixture WHERE value_text = ?", "second"))
                    check(!updateSQL("DROP TEMPORARY TABLE $fixture"))
                }
                phase = "check rollback"
                val original = client.throwQuerySQLSingle("SELECT int_col FROM test LIMIT 1")["int_col"].String.toInt()
                val abort = IllegalStateException("Abort MySQL fixture transaction")
                try {
                    client.throwTransaction { transaction ->
                        transaction.throwExecuteSQL("UPDATE test SET int_col = ? WHERE int_col = ? LIMIT 1", original + 1, original)
                        check(transaction.throwQuerySQLSingle("SELECT int_col FROM test LIMIT 1")["int_col"] == JsonPrimitive(original + 1))
                        throw abort
                    }
                } catch (error: IllegalStateException) {
                    if (error !== abort) throw error
                }
                check(client.throwQuerySQLSingle("SELECT int_col FROM test LIMIT 1")["int_col"] == JsonPrimitive(original))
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

private suspend fun MysqlExecutor.verifyTypedQueries() {
    val single = "SELECT CAST(? AS SIGNED) AS n, NULL AS label FROM test LIMIT 1"
    val empty = "SELECT CAST(0 AS SIGNED) AS n, NULL AS label FROM test LIMIT 0"
    val multiple = "SELECT CAST(2 AS SIGNED) AS n, 'two' AS label UNION ALL SELECT 1, NULL ORDER BY n"
    val expectedRows: List<TypedFixtureRow> = [TypedFixtureRow(1, null), TypedFixtureRow(2, "two")]

    check(queryOne<TypedFixtureRow>(single, 7) == TypedFixtureRow(7, null))
    check(queryList<TypedFixtureRow>(multiple) == expectedRows)
    check(throwQueryList<TypedFixtureRow>(multiple) == expectedRows)
    check(queryOne<TypedFixtureRow>(empty) == null)
    check(queryList<TypedFixtureRow>(empty) == null)
    assertFailsWith<MysqlEmptyResultException> { throwQueryOne<TypedFixtureRow>(empty) }
    assertFailsWith<MysqlEmptyResultException> { throwQueryList<TypedFixtureRow>(empty) }
    check(assertFailsWith<MysqlRowCountException> { queryOne<TypedFixtureRow>(multiple) }.rowCount == 2)

    val invalid = "SELECT 1 AS pos, 'valid' AS label UNION ALL SELECT 2, NULL UNION ALL SELECT 3, 'another' ORDER BY pos"
    val failure = assertFailsWith<MysqlResultDecodingException> { queryList<RequiredFixtureLabel>(invalid) }
    check(failure.rowNumber == 2 && failure.cause != null)
    assertFailsWith<MysqlServerException> {
        queryList<TypedFixtureRow>("SELECT mysql_fixture_missing_column FROM test")
    }
    check(throwQueryOne<TypedFixtureRow>(single, 19) == TypedFixtureRow(19, null))
}
