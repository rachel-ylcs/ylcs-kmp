package love.yinlin.benchmark.compose

import kotlinx.benchmark.*
import love.yinlin.compose.ui.widget.DataTableCell
import love.yinlin.compose.ui.widget.DataTableColumn
import love.yinlin.compose.ui.widget.DataTableItem
import love.yinlin.compose.ui.widget.DataTableNumberCell
import love.yinlin.compose.ui.widget.DataTableState
import kotlin.random.Random

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class DataTableSortBenchmark {
    @Param("128", "4096")
    var rowCount: Int = 128

    @Param("ascending", "shuffled")
    var inputOrder: String = "ascending"

    private class Row(val rank: Int) : DataTableItem() {
        override val items: List<DataTableCell> = [DataTableNumberCell(rank.toDouble())]
    }

    private lateinit var table: DataTableState<Row>

    @Setup
    open fun prepare() {
        val ranks = (0 ..< rowCount).toList()
        val input = if (inputOrder == "shuffled") ranks.shuffled(Random(42)) else ranks
        table = DataTableState([DataTableColumn("Rank")], input.map(::Row))
    }

    @Benchmark
    open fun resetAndSortAscending(): Int {
        table.clearSort()
        table.toggleSort(0)
        return table[0].rank
    }
}
