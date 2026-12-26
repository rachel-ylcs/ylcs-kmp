package love.yinlin.foundation.structure.multimap

/**
 * A set-valued map. Each key-value pair is unique and empty groups are removed automatically.
 * Instances are not thread-safe.
 */
class MultiMap<K, V>(initialCapacity: Int = 16) {
    private val groups = HashMap<K, HashSet<V>>(initialCapacity)

    var size: Int = 0
        private set

    val keyCount: Int get() = groups.size
    val isEmpty: Boolean get() = groups.isEmpty()

    fun containsKey(key: K): Boolean = key in groups

    fun contains(key: K, value: V): Boolean = groups[key]?.contains(value) == true

    fun count(key: K): Int = groups[key]?.size ?: 0

    /** Returns a snapshot of the values associated with the key. */
    operator fun get(key: K): Set<V> = groups[key]?.toSet() ?: []

    /** Visits the current group without allocating a snapshot. The action must not mutate this map. */
    fun forEachValue(key: K, action: (V) -> Unit) {
        val values = groups[key] ?: return
        for (value in values) action(value)
    }

    fun put(key: K, value: V): Boolean {
        if (!groups.getOrPut(key) { HashSet() }.add(value)) return false
        size++
        return true
    }

    fun remove(key: K, value: V): Boolean {
        val values = groups[key] ?: return false
        if (!values.remove(value)) return false
        size--
        if (values.isEmpty()) groups.remove(key)
        return true
    }

    fun removeAll(key: K): Set<V> {
        val values = groups.remove(key) ?: return []
        size -= values.size
        return values
    }

    fun clear() {
        groups.clear()
        size = 0
    }
}
