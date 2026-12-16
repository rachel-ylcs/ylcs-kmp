package love.yinlin.compose.ui.input

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NumberInputStateTest {
    @Test
    fun validationRejectsNonAsciiDigitsAndOverlongInputWithoutChangingTheCurrentValue() {
        val state = NumberInputState("0012")
        assertFailsWith<IllegalArgumentException> { state.value = "１２" }
        assertFailsWith<IllegalArgumentException> { state.value = "123456789" }
        assertEquals("0012", state.value)
        state.deleteLast()
        assertEquals("001", state.value)
        state.clear()
        state.deleteLast()
        assertTrue(state.isEmpty)
    }
}
