package love.yinlin.cs.mysql

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal class MysqlRowLayout(columns: List<MysqlColumn>) {
    private val positions = LinkedHashMap<String, Int>(columns.size).apply {
        for (index in columns.indices) put(columns[index].name, index)
    }

    fun json(cells: Array<JsonElement>): JsonObject = JsonObject(ArrayRow(positions, cells))

    fun json(first: JsonElement, second: JsonElement, third: JsonElement, fourth: JsonElement): JsonObject =
        JsonObject(SmallRow(positions, first, second, third, fourth))

    private abstract class RowMap(
        val positions: Map<String, Int>,
    ) : AbstractMap<String, JsonElement>() {
        abstract fun valueAt(index: Int): JsonElement

        override val size: Int get() = positions.size
        override fun get(key: String): JsonElement? = positions[key]?.let { valueAt(it) }
        override fun containsKey(key: String): Boolean = positions.containsKey(key)
        override val entries: Set<Map.Entry<String, JsonElement>> get() = RowEntries(this)
    }

    private class ArrayRow(
        positions: Map<String, Int>,
        private val cells: Array<JsonElement>,
    ) : RowMap(positions) {
        override fun valueAt(index: Int): JsonElement = cells[index]
    }

    private class SmallRow(
        positions: Map<String, Int>,
        private val first: JsonElement,
        private val second: JsonElement,
        private val third: JsonElement,
        private val fourth: JsonElement,
    ) : RowMap(positions) {
        override fun valueAt(index: Int): JsonElement = when (index) {
            0 -> first
            1 -> second
            2 -> third
            else -> fourth
        }
    }

    private class RowEntries(private val row: RowMap) : AbstractSet<Map.Entry<String, JsonElement>>() {
        override val size: Int get() = row.size

        override fun contains(element: Map.Entry<String, JsonElement>): Boolean =
            row[element.key]?.let { it == element.value } == true

        override fun iterator(): Iterator<Map.Entry<String, JsonElement>> {
            val iterator = row.positions.entries.iterator()
            return object : Iterator<Map.Entry<String, JsonElement>> {
                override fun hasNext(): Boolean = iterator.hasNext()
                override fun next(): Map.Entry<String, JsonElement> {
                    val entry = iterator.next()
                    return RowEntry(entry.key, row.valueAt(entry.value))
                }
            }
        }
    }

    private class RowEntry(
        override val key: String,
        override val value: JsonElement,
    ) : Map.Entry<String, JsonElement> {
        override fun equals(other: Any?): Boolean =
            other is Map.Entry<*, *> && other.key == key && other.value == value

        override fun hashCode(): Int = key.hashCode() xor value.hashCode()

        override fun toString(): String = "$key=$value"
    }
}
