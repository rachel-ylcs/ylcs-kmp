package love.yinlin.collection

import love.yinlin.foundation.structure.dependencygraph.DependencyGraph

/** Analyzes dependencies while preserving the original ordering and error API. */
class DependencyAnalyzer<K : Any, V>(
    items: Iterable<V>,
    keyProvider: (V) -> K,
    dependenciesProvider: (V) -> Iterable<K>
) {
    class UnknownDependencyError(val key: String, dependentKey: String) : Exception("$key needs an unknown dependency on $dependentKey")
    class LoopDependencyError : Exception("loop dependency error")

    val graph = DependencyGraph(items, keyProvider, dependenciesProvider)
    val result: List<V> get() = graph.topologicalOrder
    val dependenciesMap: Map<K, List<K>> get() = graph.dependenciesMap
}
