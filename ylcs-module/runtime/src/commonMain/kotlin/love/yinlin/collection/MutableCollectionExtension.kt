@file:Suppress("NOTHING_TO_INLINE")
package love.yinlin.collection

inline fun <T> MutableCollection<T>.replaceAll(other: Collection<T>) {
    this.clear()
    this.addAll(other)
}
