package love.yinlin.compose.extension

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class MutableStateTest {
    @Test
    fun dpSizeRetainsBothDimensionsAcrossSnapshotUpdates() {
        val initial = DpSize(120.dp, 80.dp)
        val updated = DpSize(64.dp, 96.dp)
        val state = mutableDpSizeStateOf(initial)
        val snapshot = Snapshot.takeSnapshot()
        try {
            Snapshot.withMutableSnapshot { state.value = updated }
            assertEquals(updated, state.value)
            assertEquals(initial, snapshot.enter { state.value })
        }
        finally { snapshot.dispose() }
    }

    @Test
    fun referenceStateKeepsAnEqualReplacementInstance() {
        val first = ComparableValue(12)
        val replacement = ComparableValue(12)
        val state = mutableRefStateOf(first)

        state.value = replacement
        assertSame(replacement, state.value)
    }

    private data class ComparableValue(val value: Int)
}
