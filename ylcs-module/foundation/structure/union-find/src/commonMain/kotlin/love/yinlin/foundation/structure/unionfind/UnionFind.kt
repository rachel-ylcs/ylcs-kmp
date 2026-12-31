package love.yinlin.foundation.structure.unionfind

/**
 * 并查集（不相交集合）。
 *
 * 元素使用 `0 ..< elementCount` 的整数索引；[find] 执行路径压缩，[union] 按分量大小合并，
 * 因此均摊复杂度接近常数。
 */
class UnionFind(val size: Int) {
    // A root stores its negated component size. Other elements store a parent index.
    private val parent: IntArray

    init {
        require(size >= 0) { "size must not be negative" }
        parent = IntArray(size) { -1 }
    }

    var componentCount: Int = size
        private set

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

    private fun checkIndex(element: Int) {
        if (element !in 0 ..< size) throw IndexOutOfBoundsException("Element $element is outside 0..<$size")
    }
}
