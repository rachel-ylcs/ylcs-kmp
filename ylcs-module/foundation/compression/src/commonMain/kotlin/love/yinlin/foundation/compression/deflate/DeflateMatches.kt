package love.yinlin.foundation.compression.deflate

internal class DeflateMatches {
    private var entries: IntArray = []
    var size: Int = 0
        private set

    fun add(position: Int, length: Int, distance: Int) {
        val index = size * 2
        if (index == entries.size) entries = entries.copyOf(maxOf(32, entries.size * 2))
        entries[index] = position
        entries[index + 1] = (length shl 16) or distance
        size++
    }

    fun position(index: Int): Int = entries[index * 2]

    fun code(index: Int): Int = entries[index * 2 + 1]

    fun clear() {
        size = 0
    }
}
