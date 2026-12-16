package love.yinlin.compose.ui.input

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals

class PickerStateTest {
    @Test
    fun datePagesAreRelativeToTheInitialMonthAcrossYears() {
        val state = DatePickerState(LocalDate(2026, 12, 31))
        val center = DatePickerState.CENTER_PAGE

        assertEquals(YearMonth(2026, 11), state.monthAt(center - 1))
        assertEquals(YearMonth(2027, 1), state.monthAt(center + 1))
    }

    @Test
    fun timeWheelsWrapInBothDirections() {
        val state = TimePickerState(LocalTime(23, 59, 58))
        assertEquals(0, TimePickerState.wheelValue(state.hours.currentPage + 1, TimePickerState.HOURS))
        assertEquals(0, TimePickerState.wheelValue(state.minutes.currentPage + 1, TimePickerState.MINUTES))
        assertEquals(59, TimePickerState.wheelValue(state.seconds.currentPage - 59, TimePickerState.SECONDS))
    }
}
