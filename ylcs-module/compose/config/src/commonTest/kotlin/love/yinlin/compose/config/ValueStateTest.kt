package love.yinlin.compose.config

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import kotlin.test.Test
import kotlin.test.assertEquals

class ValueStateTest {
    private class Storage {
        val values = mutableMapOf("count-v1" to 12, "count-v2" to 24)
        val reads: MutableList<String> = []
        val writes: MutableList<Pair<String, Int>> = []
    }

    private class Settings(storage: Storage, version: String) {
        var count by object : ValueState<Int>(version, ::mutableIntStateOf) {
            override fun kvGet(key: String): Int {
                storage.reads += key
                return storage.values.getValue(key)
            }

            override fun kvSet(key: String, value: Int) {
                storage.writes += key to value
                storage.values[key] = value
            }
        }
    }

    @Test
    fun readsOncePerDelegateAndOnlyPersistsChangedValues() {
        val storage = Storage()
        val settings = Settings(storage, "-v1")
        val cached = settings.count
        storage.values["count-v1"] = 99
        assertEquals(cached, settings.count)
        assertEquals(["count-v1"], storage.reads)

        settings.count = 12
        assertEquals(0, storage.writes.size)
        val beforeUpdate = Snapshot.takeSnapshot()
        try {
            settings.count = 30
            assertEquals(30, settings.count)
            assertEquals(12, beforeUpdate.enter { settings.count })
            assertEquals(["count-v1" to 30], storage.writes)
            assertEquals(30, Settings(storage, "-v1").count)
            assertEquals(24, Settings(storage, "-v2").count)
        }
        finally { beforeUpdate.dispose() }
    }

    @Test
    fun writingBeforeTheFirstReadInitializesStateAndStorage() {
        val storage = Storage()
        val settings = Settings(storage, "-v2")
        settings.count = 42

        assertEquals(42, settings.count)
        assertEquals(0, storage.reads.size)
        assertEquals(["count-v2" to 42], storage.writes)
        assertEquals(42, Settings(storage, "-v2").count)
    }
}
