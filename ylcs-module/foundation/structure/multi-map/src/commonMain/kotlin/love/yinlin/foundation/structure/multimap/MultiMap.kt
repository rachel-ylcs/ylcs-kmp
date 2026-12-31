package love.yinlin.foundation.structure.multimap

/**
 * A set-valued map. Each key-value pair is unique and empty groups are removed automatically.
 * Instances are not thread-safe.
 */
class MultiMap<K, V>(initialCapacity: Int = 16) {
    private class Group<V>(var first: V?) {
        var values: HashSet<V>? = null
        val size: Int get() = values?.size ?: 1

        @Suppress("UNCHECKED_CAST")
        fun singleton(): V = first as V
    }

    private val groups = HashMap<K, Group<V>>(initialCapacity)

    var size: Int = 0
        private set

    val keyCount: Int get() = groups.size
    val isEmpty: Boolean get() = groups.isEmpty()

    fun containsKey(key: K): Boolean = key in groups

    fun contains(key: K, value: V): Boolean {
        val group = groups[key] ?: return false
        val values = group.values
        return if (values == null) group.first == value else value in values
    }

    fun count(key: K): Int = groups[key]?.size ?: 0

    /** Returns a snapshot of the values associated with the key. */
    operator fun get(key: K): Set<V> {
        val group = groups[key] ?: return []
        return group.values?.toSet() ?: [group.singleton()]
    }

    /** Visits the current group without allocating a snapshot. The action must not mutate this map. */
    fun forEachValue(key: K, action: (V) -> Unit) {
        val group = groups[key] ?: return
        val values = group.values
        if (values == null) action(group.singleton())
        else {
            for (value in values) action(value)
        }
    }

    fun put(key: K, value: V): Boolean {
        val group = groups[key]
        if (group == null) groups[key] = Group(value)
        else {
            val values = group.values
            if (values != null) {
                if (!values.add(value)) return false
            }
            else {
                if (group.first == value) return false
                val expanded = HashSet<V>()
                expanded.add(group.singleton())
                if (!expanded.add(value)) return false
                group.values = expanded
                group.first = null
            }
        }
        size++
        return true
    }

    fun remove(key: K, value: V): Boolean {
        val group = groups[key] ?: return false
        val values = group.values
        if (values == null) {
            if (group.first != value) return false
            groups.remove(key)
        }
        else {
            if (!values.remove(value)) return false
            if (values.isEmpty()) groups.remove(key)
        }
        size--
        return true
    }

    fun removeAll(key: K): Set<V> {
        val group = groups.remove(key) ?: return []
        size -= group.size
        return group.values ?: [group.singleton()]
    }

    fun clear() {
        groups.clear()
        size = 0
    }
}
