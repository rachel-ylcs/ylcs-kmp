package love.yinlin.cs.mysql

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.*

class MysqlExecutorTest {
    @Serializable
    private data class Record(val id: Int)

    private class MemoryExecutor(
        private val ids: List<Int> = [],
        private val affected: Long = 0L,
        private val generated: ULong? = null,
        private val error: MysqlException? = null,
    ) : MysqlExecutor() {
        override suspend fun run(sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse {
            if (error != null) throw error
            return when (mode) {
                MysqlResultMode.EXECUTION -> MysqlResponse.Execution(MysqlExecutionResult(affected, generated))
                is MysqlResultMode.EachRow, is MysqlResultMode.Single -> {
                    val column = mode.decoder.column("id", MysqlType.BIGINT)
                    var index = -1
                    MysqlRowDecoder.read(mode, ids.size, [column], next = { ++index < ids.size }) { _, _ ->
                        JsonPrimitive(ids[index].toLong())
                    }
                }
            }
        }
    }

    @Test
    fun distinguishesOneRowMissingRowsAndMultipleRows() = runTest {
        assertEquals(Record(7), MemoryExecutor([7]).queryOne<Record>("SELECT id"))
        assertEquals([Record(7), Record(8)], MemoryExecutor([7, 8]).query<Record>("SELECT id"))
        assertFailsWith<MysqlException.EmptyResult> { MemoryExecutor().queryOne<Record>("SELECT id") }
        val extra = MemoryExecutor([7, 8])
        assertFailsWith<MysqlException.RowCount> { extra.queryOneJson("SELECT id") }
        assertNull(extra.queryOneNull<Record>("SELECT id"))
    }

    @Test
    fun distinguishesZeroAffectedRowsAndDuplicateKeys() = runTest {
        val empty = MemoryExecutor()
        assertFalse(empty.execute("DELETE FROM sample"))
        assertFailsWith<MysqlException.Driver> { empty.executeAffect("DELETE FROM sample") }
        val duplicate = MemoryExecutor(error = MysqlException.Server(1062, "23000", "duplicate"))
        assertFalse(duplicate.insertDuplicate("INSERT INTO sample VALUES (1)"))
        assertFailsWith<MysqlException.Server> {
            MemoryExecutor(error = MysqlException.Server(1146, "42S02", "missing")).insertDuplicate("INSERT INTO sample VALUES (1)")
        }
        val inserted = MemoryExecutor(affected = 2, generated = ULong.MAX_VALUE)
        assertTrue(inserted.insertDuplicate("INSERT INTO sample VALUES (1), (2)"))
        assertEquals(2L, inserted.executeAffect("UPDATE sample SET id = 3"))
        assertEquals(ULong.MAX_VALUE, inserted.insertGenerated("INSERT INTO sample VALUES (3)"))
    }
}
