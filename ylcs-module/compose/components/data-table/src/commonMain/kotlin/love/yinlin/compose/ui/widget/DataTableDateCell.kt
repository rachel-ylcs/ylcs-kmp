package love.yinlin.compose.ui.widget

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.datetime.LocalDate
import love.yinlin.time.Clock
import love.yinlin.time.Current
import love.yinlin.time.StandardFormatter

@Stable
open class DataTableDateCell(initialValue: LocalDate = Clock.Current.date) : DataTableCell(), DataTableSortableCell {
    private var value by mutableStateOf(initialValue)

    override val text: String get() = StandardFormatter.Date.format(value) ?: ""
    override val sortType = DataTableDateCell::class

    override fun update(value: String): Boolean {
        this.value = StandardFormatter.Date.parse(value.trim()) ?: return false
        return true
    }

    override fun compareTo(other: DataTableSortableCell): Int = value.compareTo((other as DataTableDateCell).value)

    override fun captureValue(): () -> Unit {
        val initial = value
        return { value = initial }
    }
}
