@file:Suppress("NOTHING_TO_INLINE")
package love.yinlin.collection

inline fun <K, V> MutableMap<K, V>.forEachMutable(action: (MutableMap.MutableEntry<K, V>) -> Unit) {
    for (iter in entries) action(iter)
}

inline fun <K, V> MutableMap<K, V>.fill(action: (V) -> V) = forEachMutable { it.setValue(action(it.value)) }

inline fun <K, V> MutableMap<K, V>.fill(value: V) = forEachMutable { it.setValue(value) }

inline fun <K, V> MutableMap<K, V>.replaceAll(other: Map<K, V>) {
    this.clear()
    this.putAll(other)
}

/**
 * 找到指定值并修改它然后返回新值
 */
inline fun <K, V : Any> MutableMap<K, V>.findReplace(key: K, block: (V) -> V): V? {
    val entry = entries.find { it.key == key }
    return if (entry != null) {
        val newValue = block(entry.value)
        entry.setValue(newValue)
        newValue
    } else null
}
