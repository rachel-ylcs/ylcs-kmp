package love.yinlin.extension

//  ----------  MutableMap  ----------

inline fun <K, V> MutableMap<K, V>.forMutableEach(action: (MutableMap.MutableEntry<K, V>) -> Unit) {
    for (iter in this) action(iter)
}

inline fun <K, V> MutableMap<K, V>.setAll(action: (V) -> V) {
    for (iter in this) iter.setValue(action(iter.value))
}

fun <K, V> MutableMap<K, V>.setAll(value: V) {
    for (iter in this) iter.setValue(value)
}

//  ----------  Data Change  ----------

fun <T> MutableList<T>.moveItem(fromIndex: Int, toIndex: Int) {
    if (fromIndex in indices && toIndex in 0 .. size) {
        val item = removeAt(fromIndex)
        add(toIndex.coerceAtMost(size), item)
    }
}

// 将容器替换为另一个容器
fun <T> MutableCollection<T>.replaceAll(other: Collection<T>) {
    this.clear()
    this.addAll(other)
}

// 将容器替换为另一个容器
fun <K, V> MutableMap<K, V>.replaceAll(other: Map<K, V>) {
    this.clear()
    this.putAll(other)
}

//  ----------  Data Find  ----------

// 在集合中查找计算结果与value相同的元素
inline fun <T, V> V.findSelf(collection: Iterable<T>, predicate: (T) -> V): T? =
    collection.find { predicate(it) == this }

// 若查找到元素则对这个元素执行操作并返回结果
inline fun <T, R> Iterable<T>.findRun(predicate: (T) -> Boolean, block: (T) -> R): R? =
    this.find(predicate = predicate)?.let { block(it) }

// 若查找到元素则对这个元素执行操作并返回结果
inline fun <T, R> MutableCollection<T>.findModify(predicate: (T) -> Boolean, block: MutableCollection<T>.(T) -> R): R? =
    this.find(predicate = predicate)?.let { block(it) }

// 若查找到元素则对这个元素执行操作并将结果赋值给自身
inline fun <T> MutableList<T>.findAssign(value: T, block: (T) -> T): T? {
    val index = this.indexOf(value)
    return if (index != -1) {
        val newValue = block(this[index])
        this[index] = newValue
        newValue
    } else null
}

inline fun <T> MutableList<T>.findAssign(predicate: (T) -> Boolean, block: (T) -> T): T? {
    val index = this.indexOfFirst(predicate = predicate)
    return if (index != -1) {
        val newValue = block(this[index])
        this[index] = newValue
        newValue
    } else null
}

inline fun <K, V> MutableMap<K, V>.findAssign(key: K, block: (V) -> V): V? = this[key]?.let { value ->
    val newValue = block(value)
    this[key] = newValue
    newValue
}
