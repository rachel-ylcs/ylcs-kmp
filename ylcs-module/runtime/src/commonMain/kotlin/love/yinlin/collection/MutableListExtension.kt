package love.yinlin.collection

fun <T> MutableList<T>.moveItem(fromIndex: Int, toIndex: Int) {
    if (fromIndex in indices && toIndex in 0 .. size) {
        val item = this.removeAt(fromIndex)
        this.add(toIndex.coerceAtMost(size), item)
    }
}

/**
 * 找到指定值并修改它然后返回新值
 */
inline fun <T : Any> MutableList<T>.findReplace(value: T, block: (T) -> T): T? {
    val index = this.indexOf(value)
    return if (index != -1) {
        val newValue = block(this[index])
        this[index] = newValue
        newValue
    } else null
}

/**
 * 找到符合条件的值并修改它然后返回新值
 */
inline fun <T : Any> MutableList<T>.findReplace(predicate: (T) -> Boolean, block: (T) -> T): T? {
    val index = this.indexOfFirst(predicate)
    return if (index != -1) {
        val newValue = block(this[index])
        this[index] = newValue
        newValue
    } else null
}

inline fun <T : Any> MutableList<T>.remove(predicate: (T) -> Boolean): T? {
    val index = this.indexOfFirst(predicate)
    return if (index != -1) this.removeAt(index) else null
}
