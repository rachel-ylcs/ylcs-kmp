package love.yinlin.foundation.structure.lrumap

/**
 * Maps keys to values and tracks access order independently from the eviction policy.
 * Lookup through [get] and updates through [put] mark an entry as most recently used.
 * Instances are not thread-safe.
 */
class LruMap<K, V : Any>(initialCapacity: Int = 16) {
    data class Entry<K, V>(val key: K, val value: V)

    private class Node<K, V>(val key: K, var value: V) {
        var previous: Node<K, V>? = null
        var next: Node<K, V>? = null
    }

    private val nodes = HashMap<K, Node<K, V>>(initialCapacity)
    private var oldest: Node<K, V>? = null
    private var newest: Node<K, V>? = null

    val size: Int get() = nodes.size
    val isEmpty: Boolean get() = nodes.isEmpty()

    operator fun contains(key: K): Boolean = key in nodes

    fun peek(key: K): V? = nodes[key]?.value

    operator fun get(key: K): V? {
        val node = nodes[key] ?: return null
        promote(node)
        return node.value
    }

    fun touch(key: K): Boolean {
        val node = nodes[key] ?: return false
        promote(node)
        return true
    }

    fun put(key: K, value: V): V? {
        val existing = nodes[key]
        if (existing != null) {
            val previous = existing.value
            existing.value = value
            promote(existing)
            return previous
        }
        val node = Node(key, value)
        nodes[key] = node
        append(node)
        return null
    }

    fun remove(key: K): V? {
        val node = nodes.remove(key) ?: return null
        unlink(node)
        return node.value
    }

    fun peekOldest(): Entry<K, V>? = oldest?.let { Entry(it.key, it.value) }

    fun removeOldest(): Entry<K, V>? {
        val node = oldest ?: return null
        nodes.remove(node.key)
        val next = node.next
        oldest = next
        if (next == null) newest = null
        else next.previous = null
        return Entry(node.key, node.value)
    }

    fun clear() {
        nodes.clear()
        oldest = null
        newest = null
    }

    private fun promote(node: Node<K, V>) {
        val next = node.next ?: return
        val previous = node.previous
        if (previous == null) oldest = next
        else previous.next = next
        next.previous = previous
        val last = newest!!
        last.next = node
        node.previous = last
        node.next = null
        newest = node
    }

    private fun append(node: Node<K, V>) {
        val previous = newest
        node.previous = previous
        if (previous == null) oldest = node
        else previous.next = node
        newest = node
    }

    private fun unlink(node: Node<K, V>) {
        val previous = node.previous
        val next = node.next
        if (previous == null) oldest = next
        else previous.next = next
        if (next == null) newest = previous
        else next.previous = previous
    }
}
