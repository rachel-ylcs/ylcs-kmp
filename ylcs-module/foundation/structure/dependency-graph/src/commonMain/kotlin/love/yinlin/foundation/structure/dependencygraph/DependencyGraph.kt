package love.yinlin.foundation.structure.dependencygraph

import love.yinlin.collection.DependencyAnalyzer

/**
 * Immutable directed acyclic graph indexed by unique keys.
 *
 * Dependencies precede their dependents in [topologicalOrder]. Independent nodes are
 * queued in input order. Duplicate keys keep the last value at the first key position.
 * Repeated edges and self references are ignored, as in [DependencyAnalyzer].
 */
class DependencyGraph<K : Any, V>(
    items: Iterable<V>,
    keyProvider: (V) -> K,
    dependenciesProvider: (V) -> Iterable<K>
) {
    private val indexes: HashMap<K, Int>
    private val keys: List<K>
    private val values: List<V>
    private val dependencyOffsets: IntArray
    private val dependencies: IntArray
    private val dependentOffsets: IntArray
    private val dependents: IntArray

    val size: Int get() = keys.size
    val topologicalOrder: List<V>

    init {
        val initialCapacity = (items as? Collection<*>)?.size ?: 16
        indexes = HashMap(initialCapacity)
        val nodeKeys = ArrayList<K>(initialCapacity)
        val nodeValues = ArrayList<V>(initialCapacity)
        for (value in items) {
            val key = keyProvider(value)
            val index = indexes[key]
            if (index == null) {
                indexes[key] = nodeKeys.size
                nodeKeys += key
                nodeValues += value
            }
            else nodeValues[index] = value
        }
        keys = nodeKeys
        values = nodeValues
        val nodeCount = keys.size

        dependencyOffsets = IntArray(nodeCount + 1)
        var edges = IntArray(nodeCount)
        var edgeCount = 0
        val seenFrom = IntArray(nodeCount) { -1 }
        val reverseDegrees = IntArray(nodeCount)
        for (node in 0 ..< nodeCount) {
            for (dependency in dependenciesProvider(values[node])) {
                val target = indexes[dependency] ?: throw DependencyAnalyzer.UnknownDependencyError(keys[node].toString(), dependency.toString())
                if (target == node || seenFrom[target] == node) continue
                seenFrom[target] = node
                if (edgeCount == edges.size) edges = edges.copyOf(edgeCount + maxOf(edgeCount ushr 1, 1))
                edges[edgeCount++] = target
                reverseDegrees[target]++
            }
            dependencyOffsets[node + 1] = edgeCount
        }
        dependencies = if (edgeCount == edges.size) edges else edges.copyOf(edgeCount)

        dependentOffsets = IntArray(nodeCount + 1)
        // Reuse the scratch arrays as reverse-edge cursors and pending dependency counts.
        val nextDependent = reverseDegrees
        val incoming = seenFrom
        for (node in 0 ..< nodeCount) {
            val offset = dependentOffsets[node]
            dependentOffsets[node + 1] = offset + nextDependent[node]
            nextDependent[node] = offset
            incoming[node] = dependencyOffsets[node + 1] - dependencyOffsets[node]
        }
        dependents = IntArray(edgeCount)
        for (node in 0 ..< nodeCount) {
            for (edge in dependencyOffsets[node] ..< dependencyOffsets[node + 1]) {
                val target = dependencies[edge]
                dependents[nextDependent[target]++] = node
            }
        }

        val order = IntArray(nodeCount)
        var head = 0
        var tail = 0
        for (node in 0 ..< nodeCount) if (incoming[node] == 0) order[tail++] = node
        while (head < tail) {
            val node = order[head++]
            for (edge in dependentOffsets[node] ..< dependentOffsets[node + 1]) {
                val dependent = dependents[edge]
                if (--incoming[dependent] == 0) order[tail++] = dependent
            }
        }
        if (tail != nodeCount) throw DependencyAnalyzer.LoopDependencyError()
        topologicalOrder = object : AbstractList<V>() {
            override val size: Int get() = order.size
            override fun get(index: Int): V = nodeValues[order[index]]
        }
    }

    val dependenciesMap: Map<K, List<K>> by lazy {
        val result = LinkedHashMap<K, List<K>>(size + size / 3 + 1)
        for (node in keys.indices) result[keys[node]] = adjacent(node, dependencyOffsets, dependencies)
        result
    }

    operator fun contains(key: K): Boolean = key in indexes

    operator fun get(key: K): V? = indexes[key]?.let { values[it] }

    fun directDependencies(key: K): List<K> = adjacent(indexes[key] ?: -1, dependencyOffsets, dependencies)

    fun directDependents(key: K): List<K> = adjacent(indexes[key] ?: -1, dependentOffsets, dependents)

    /** Returns reachable prerequisites once each, in breadth-first discovery order. */
    fun transitiveDependencies(key: K): List<K> = reachable(key, dependencyOffsets, dependencies)

    /** Returns all nodes affected by [key], in breadth-first discovery order. */
    fun transitiveDependents(key: K): List<K> = reachable(key, dependentOffsets, dependents)

    private fun adjacent(node: Int, offsets: IntArray, edges: IntArray): List<K> {
        if (node < 0) return []
        val first = offsets[node]
        val count = offsets[node + 1] - first
        if (count == 0) return []
        val nodeKeys = keys
        return object : AbstractList<K>() {
            override val size: Int get() = count
            override fun get(index: Int): K {
                if (index !in 0 ..< count) throw IndexOutOfBoundsException("index: $index, size: $count")
                return nodeKeys[edges[first + index]]
            }
        }
    }

    private fun reachable(key: K, offsets: IntArray, edges: IntArray): List<K> {
        val start = indexes[key] ?: return []
        val first = offsets[start]
        val end = offsets[start + 1]
        if (first == end) return []
        if (end == first + 1) {
            val target = edges[first]
            if (offsets[target] == offsets[target + 1]) return [keys[target]]
        }
        // Follow the unbranched prefix before allocating breadth-first traversal state.
        // In a DAG, descendants of the branch cannot reach any node in this prefix.
        var branch = start
        var prefixLength = 0
        while (offsets[branch + 1] == offsets[branch] + 1) {
            branch = edges[offsets[branch]]
            prefixLength++
        }
        if (offsets[branch] == offsets[branch + 1]) {
            var node = start
            return List(prefixLength) {
                node = edges[offsets[node]]
                keys[node]
            }
        }

        val seen = BooleanArray(size)
        val queue = IntArray(size)
        var head = 0
        var tail = 1
        seen[branch] = true
        queue[0] = branch
        while (head < tail) {
            val node = queue[head++]
            for (edge in offsets[node] ..< offsets[node + 1]) {
                val target = edges[edge]
                if (!seen[target]) {
                    seen[target] = true
                    queue[tail++] = target
                }
            }
        }
        if (prefixLength == 0) return List(tail - 1) { keys[queue[it + 1]] }

        val result = ArrayList<K>(prefixLength + tail - 1)
        var node = start
        repeat(prefixLength) {
            node = edges[offsets[node]]
            result.add(keys[node])
        }
        for (index in 1 ..< tail) result.add(keys[queue[index]])
        return result
    }
}
