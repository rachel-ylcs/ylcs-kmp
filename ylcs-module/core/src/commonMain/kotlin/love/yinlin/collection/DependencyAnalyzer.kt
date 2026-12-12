package love.yinlin.collection

/**
 * 依赖分析器
 *
 * 为集合拓扑排序分析依赖关系生成按依赖有序列表和依赖图
 *
 * @param K 唯一依赖键
 * @param V 值
 * @param items 待排序的集合
 * @param keyProvider 键值提供器
 * @param dependenciesProvider 依赖提供器
 */
class DependencyAnalyzer<K : Any, V>(
    items: Iterable<V>,
    keyProvider: (V) -> K,
    dependenciesProvider: (V) -> Iterable<K>
) {
    class UnknownDependencyError(val key: String, dependentKey: String) : Exception("$key needs an unknown dependency on $dependentKey")
    class LoopDependencyError : Exception("loop dependency error")

    /**
     * 依赖顺序正确的列表
     *
     * 可以按照序号递增参与构造任务，序号递减参与析构任务
     * 在并发任务中可以根据依赖图依次await
     */
    val result: List<V>
    val dependenciesMap: Map<K, List<K>>

    init {
        // 键值图
        val keyMap = items.associateBy(keyProvider)
        val nodeCount = keyMap.size

        // 依赖图、入度表、邻接表都按节点数预分配，避免反复扩容重哈希
        val rawDependenciesMap = LinkedHashMap<K, List<K>>(nodeCount)
        val inDegree = LinkedHashMap<K, Int>(nodeCount)
        val adjacencyList = HashMap<K, MutableList<K>>(nodeCount)

        // 初始化入度表
        for ((key, value) in keyMap) {
            // 过滤依赖：排除自身依赖并去重，单个节点的依赖项通常很少，线性判重即可
            val filterDependencies: MutableList<K> = []
            for (dependentKey in dependenciesProvider(value)) {
                if (dependentKey != key && dependentKey !in filterDependencies) filterDependencies += dependentKey
            }

            // 判断是否存在未知依赖
            for (dependentKey in filterDependencies) {
                if (dependentKey !in keyMap) throw UnknownDependencyError(key.toString(), dependentKey.toString())
            }

            rawDependenciesMap[key] = filterDependencies
            inDegree[key] = filterDependencies.size

            for (dependentKey in filterDependencies) {
                adjacencyList.getOrPut(dependentKey, ::mutableListOf).add(key)
            }
        }

        // 初始化队列
        val queue = ArrayDeque<K>()
        for ([key, degree] in inDegree) {
            if (degree == 0) queue += key
        }

        val rawResult: MutableList<V> = ArrayList(nodeCount)

        // BFS
        while (queue.isNotEmpty()) {
            val currentKey = queue.removeAt(0)
            rawResult += keyMap[currentKey] ?: throw UnknownDependencyError(currentKey.toString(), "")

            val dependents = adjacencyList[currentKey]
            if (dependents != null) {
                for (dependentKey in dependents) {
                    val updatedDegree = (inDegree[dependentKey] ?: 0) - 1
                    inDegree[dependentKey] = updatedDegree
                    if (updatedDegree == 0) queue += dependentKey
                }
            }
        }

        // 循环依赖
        if (rawResult.size != nodeCount) throw LoopDependencyError()

        result = rawResult
        dependenciesMap = rawDependenciesMap
    }
}
