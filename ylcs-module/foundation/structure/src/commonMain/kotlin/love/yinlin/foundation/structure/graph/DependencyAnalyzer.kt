package love.yinlin.foundation.structure.graph

class DependencyAnalyzer<K : Any, V>(
    items: Iterable<V>,
    keyProvider: (V) -> K,
    dependenciesProvider: (V) -> Iterable<K>
) {
    val graph = DependencyGraph(items, keyProvider, dependenciesProvider)
    val result: List<V> get() = graph.topologicalOrder
    val dependenciesMap: Map<K, List<K>> get() = graph.dependenciesMap
}
