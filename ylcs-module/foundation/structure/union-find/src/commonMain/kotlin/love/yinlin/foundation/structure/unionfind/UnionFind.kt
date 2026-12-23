package love.yinlin.foundation.structure.unionfind

/**
 * 并查集（不相交集合）。
 *
 * 元素使用 `0 ..< elementCount` 的整数索引；[find] 执行路径压缩，[union] 按分量大小合并，
 * 因此均摊复杂度接近常数。
 */
class UnionFind(val size: Int) {
    private val parent: IntArray
    private val sizes: IntArray

    init {
        require(size >= 0) { "size must not be negative" }
        parent = IntArray(size) { it }
        sizes = IntArray(size) { 1 }
    }

    var componentCount: Int = size
        private set

    fun find(element: Int): Int {
        checkIndex(element)
        var root = element
        while (parent[root] != root) root = parent[root]
        var current = element
        while (parent[current] != current) {
            val next = parent[current]
            parent[current] = root
            current = next
        }
        return root
    }

    fun union(first: Int, second: Int): Boolean {
        val rootFirst = find(first)
        val rootSecond = find(second)
        if (rootFirst == rootSecond) return false

        if (sizes[rootFirst] < sizes[rootSecond]) {
            parent[rootFirst] = rootSecond
            sizes[rootSecond] += sizes[rootFirst]
        } else {
            parent[rootSecond] = rootFirst
            sizes[rootFirst] += sizes[rootSecond]
        }
        componentCount--
        return true
    }

    fun connected(first: Int, second: Int): Boolean = find(first) == find(second)

    fun componentSize(element: Int): Int = sizes[find(element)]

    private fun checkIndex(element: Int) {
        if (element !in 0 ..< size) throw IndexOutOfBoundsException("Element $element is outside 0..<$size")
    }
}
