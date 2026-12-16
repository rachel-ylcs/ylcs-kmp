package love.yinlin.compose.ui.widget

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class CalendarStateTest {
    @Test
    fun pagerOffsetCrossesYearBoundariesAndAlwaysReturnsTheFirstOfTheMonth() {
        val january = LocalDate(2026, 1, 31)
        val december = LocalDate(2026, 12, 31)

        assertEquals(LocalDate(2025, 12, 1), CalendarState.indexShadowDate(4, january))
        assertEquals(LocalDate(2026, 1, 1), CalendarState.indexShadowDate(5, january))
        assertEquals(LocalDate(2027, 1, 1), CalendarState.indexShadowDate(6, december))
    }
}
