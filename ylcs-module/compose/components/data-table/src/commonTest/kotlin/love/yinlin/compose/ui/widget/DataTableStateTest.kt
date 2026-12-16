package love.yinlin.compose.ui.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DataTableStateTest {
    private class Row(value: Double) : DataTableItem() {
        val number = DataTableNumberCell(value)
        override val items: List<DataTableCell> = [number]
    }

    @Test
    fun sortingUsesNumericOrderAndRemovalTargetsTheVisibleRow() {
        val ten = Row(10.0)
        val two = Row(2.0)
        val three = Row(3.0)
        val state = DataTableState([DataTableColumn("Value")], [three, two, ten])

        state.toggleSort(0)
        assertEquals([two, three, ten], state.rows)
        assertSame(two, state.remove(0))
        state.toggleSort(0)
        assertEquals([ten, three], state.rows)
        state.toggleSort(0)
        assertEquals(DataTableSortDirection.None, state.sortDirection)
        assertEquals([three, ten], state.rows)
    }

    @Test
    fun cancelRestoresTheEditedValueAfterValidAndInvalidInput() {
        val row = Row(12.0)
        val state = DataTableState([DataTableColumn("Value")], [row])
        state.editCell(0, 0)
        val edit = assertNotNull(state.editing)

        assertTrue(edit.updateText("25"))
        assertEquals("25", row.number.text)
        assertTrue(edit.updateText("1e"))
        assertTrue(state.error)
        assertEquals("25", row.number.text)

        edit.cancel()
        assertEquals("12", row.number.text)
        assertFalse(state.error)
    }
}
