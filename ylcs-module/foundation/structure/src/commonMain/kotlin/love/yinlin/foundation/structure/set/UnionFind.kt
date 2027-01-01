package love.yinlin.foundation.structure.set

/**
 * 并查集
 */
class UnionFind(val size: Int) {
    private val parent: IntArray

    init {
        require(size >= 0) { "size must not be negative" }
        parent = IntArray(size) { -1 }
    }

    var componentCount: Int = size
        private set

    private fun checkIndex(element: Int) {
        if (element !in 0 ..< size) throw IndexOutOfBoundsException("Element $element is outside 0..<$size")
    }

    fun find(element: Int): Int {
        checkIndex(element)
        val parents = parent
        var current = element
        var next = parents[current]

        while (next >= 0) {
            val grandparent = parents[next]
            if (grandparent < 0) return next
            parents[current] = grandparent
            current = grandparent
            next = parents[current]
        }

        return current
    }

    fun union(first: Int, second: Int): Boolean {
        val rootFirst = find(first)
        val rootSecond = find(second)
        if (rootFirst == rootSecond) return false

        val firstSize = parent[rootFirst]
        val secondSize = parent[rootSecond]

        if (firstSize > secondSize) {
            parent[rootFirst] = rootSecond
            parent[rootSecond] = firstSize + secondSize
        }
        else {
            parent[rootSecond] = rootFirst
            parent[rootFirst] = firstSize + secondSize
        }

        componentCount--
        return true
    }

    fun connected(first: Int, second: Int): Boolean = find(first) == find(second)

    fun componentSize(element: Int): Int = -parent[find(element)]
}
