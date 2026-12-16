package love.yinlin.compose.ui.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HexViewStateTest {
    @Test
    fun extendingSelectionInEitherDirectionKeepsItsAnchor() {
        val state = HexViewState(ByteArray(8))
        state.select(4)
        state.select(1, extend = true)
        assertEquals(1 .. 4, state.selectedRange)

        state.select(7, extend = true)
        assertEquals(4 .. 7, state.selectedRange)
        assertFailsWith<IllegalArgumentException> { state.select(4, 8) }
        assertEquals(4 .. 7, state.selectedRange)

        state.clearSelection()
        assertEquals(IntRange.EMPTY, state.selectedRange)
        assertEquals(-1, state.selectedIndex)
    }
}
