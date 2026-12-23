package love.yinlin.foundation.text.diff

internal enum class DiffEditKind { Equal, Delete, Insert }

internal data class DiffEditRange(val kind: DiffEditKind, val length: Int)

/**
 * Myers 最短编辑脚本算法。
 *
 * 工作量为对角线与蛇形比较的步数之和；达到上限时 `diffOrNull` 返回 `null`。
 */
internal object MyersDiff {
    fun diff(oldSize: Int, newSize: Int, maxWork: Long, same: (Int, Int) -> Boolean): List<DiffEditRange> =
        diffOrNull(oldSize, newSize, maxWork, same) ?: throw DiffLimitExceededException(maxWork)

    fun diffOrNull(oldSize: Int, newSize: Int, maxWork: Long, same: (Int, Int) -> Boolean): List<DiffEditRange>? {
        if (oldSize == 0 && newSize == 0) return []
        if (oldSize == 0) return [DiffEditRange(DiffEditKind.Insert, newSize)]
        if (newSize == 0) return [DiffEditRange(DiffEditKind.Delete, oldSize)]

        val max = oldSize + newSize
        val offset = max + 1
        val v = IntArray(2 * max + 3)
        val trace = ArrayList<IntArray>()
        var work = 0L
        var finalD = -1

        find@ for (d in 0 .. max) {
            trace += IntArray(2 * d + 1) { index -> v[offset - d + index] }

            var k = -d
            while (k <= d) {
                work++
                if (work > maxWork) return null

                val index = offset + k
                var x = if (k == -d || (k != d && v[index - 1] < v[index + 1])) v[index + 1] else v[index - 1] + 1
                var y = x - k
                while (x < oldSize && y < newSize && same(x, y)) {
                    x++
                    y++
                    work++
                    if (work > maxWork) return null
                }
                v[index] = x

                if (x >= oldSize && y >= newSize) {
                    finalD = d
                    break@find
                }
                k += 2
            }
        }

        if (finalD < 0) return null

        val reversed = ArrayList<DiffEditRange>()
        var x = oldSize
        var y = newSize
        var d = finalD
        while (d > 0) {
            val snapshot = trace[d]
            val k = x - y
            val prevK = if (k == -d || (k != d && valueAt(snapshot, d, k - 1) < valueAt(snapshot, d, k + 1))) k + 1 else k - 1
            val prevX = valueAt(snapshot, d, prevK)
            val prevY = prevX - prevK

            var diagonal = 0
            while (x > prevX && y > prevY) {
                x--
                y--
                diagonal++
            }
            appendRange(reversed, DiffEditKind.Equal, diagonal)

            if (x == prevX) {
                y--
                appendRange(reversed, DiffEditKind.Insert, 1)
            } else {
                x--
                appendRange(reversed, DiffEditKind.Delete, 1)
            }
            d--
        }
        if (x > 0) appendRange(reversed, DiffEditKind.Equal, x)

        val result = ArrayList<DiffEditRange>(reversed.size)
        for (index in reversed.lastIndex downTo 0) {
            val range = reversed[index]
            appendRange(result, range.kind, range.length)
        }
        return result
    }

    private fun valueAt(snapshot: IntArray, d: Int, k: Int): Int = if (k in -d .. d) snapshot[k + d] else 0

    private fun appendRange(ranges: MutableList<DiffEditRange>, kind: DiffEditKind, length: Int) {
        if (length <= 0) return
        val last = ranges.lastOrNull()
        if (last != null && last.kind == kind) ranges[ranges.lastIndex] = DiffEditRange(kind, last.length + length)
        else ranges += DiffEditRange(kind, length)
    }
}
