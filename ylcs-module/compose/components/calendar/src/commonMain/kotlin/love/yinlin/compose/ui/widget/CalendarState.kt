package love.yinlin.compose.ui.widget

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import love.yinlin.time.Clock
import love.yinlin.time.Today

@Stable
class CalendarState : PagerState(currentPage = 5) {
    override val pageCount: Int = 12

    val currentDate: LocalDate by derivedStateOf { indexShadowDate(settledPage) }

    companion object {
        internal fun indexShadowDate(index: Int, today: LocalDate = Clock.Today): LocalDate {
            val value = index - 5 + today.month.number
            return if (value <= 0) LocalDate(year = today.year - 1, month = value + 12, day = 1)
            else if (value > 12) LocalDate(year = today.year + 1, month = value - 12, day = 1)
            else LocalDate(year = today.year, month = value, day = 1)
        }
    }
}
