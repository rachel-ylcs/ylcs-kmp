package love.yinlin.compose.ui.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class LogOutputStateTest {
    @Test
    fun oversizedBatchKeepsTheNewestLinesAndTheirOriginalSequence() {
        val state = LogOutputState(capacity = 2)
        state.append("old")
        state.append("first\nsecond\nthird")

        assertEquals(["second", "third"], state.entries.map { it.text })
        assertEquals([2L, 3L], state.entries.map { it.id })
        assertEquals(2L, state.discarded)
        assertEquals(2L, state.revision)
    }

    @Test
    fun ansiStyleSurvivesNewlinesWithinABatchAndResetsOnTheNextAppend() {
        val state = LogOutputState()
        state.append("\u001b[1;38;2;12;34;56mfirst\nsecond")
        state.append("plain")

        val style = state.entries[1].spans.single().style
        assertEquals(AnsiColor.Rgb(12, 34, 56), style.foreground)
        assertEquals(true, style.bold)
        assertEquals(LogStyle(), state.entries.last().spans.single().style)
        assertFalse(state.plainText.contains('\u001b'))
    }

    @Test
    fun carriageReturnReplacesProgressWithoutDroppingTheFollowingLine() {
        val state = LogOutputState()
        state.append("10%\r100%\r\ndone")

        assertEquals(["100%", "done"], state.entries.map { it.text })
    }
}
