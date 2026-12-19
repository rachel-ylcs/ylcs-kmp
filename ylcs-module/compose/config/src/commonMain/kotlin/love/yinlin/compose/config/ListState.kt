package love.yinlin.compose.config

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastMap
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import love.yinlin.compose.collection.remove
import love.yinlin.collection.replaceAll
import love.yinlin.foundation.kv.KV

@Stable
open class ListState<T : Any>(
    kv: KV,
    name: String,
    version: String?,
    itemSerializer: KSerializer<T>,
    defaultFactory: () -> List<T>
) : CollectionState<List<T>, SnapshotStateList<T>>(
    kv = kv,
    name = name,
    version = version,
    serializer = ListSerializer(itemSerializer),
    stateFactory = { it.toMutableStateList() },
    defaultFactory = defaultFactory
) {
    override val size: Int get() = state.size

    override val isEmpty: Boolean get() = state.isEmpty()

    override val isNotEmpty: Boolean get() = state.isNotEmpty()

    operator fun set(index: Int, item: T) {
        state[index] = item
        save()
    }

    operator fun get(index: Int): T = state[index]

    inline fun <R> map(transform: (T) -> R): List<R> = items.fastMap(transform)

    operator fun iterator(): Iterator<T> = state.iterator()

    fun withIndex(): Iterable<IndexedValue<T>> = state.withIndex()

    inline fun contains(predicate: (T) -> Boolean): Boolean = items.fastAny(predicate)

    operator fun plusAssign(item: T) {
        state += item
        save()
    }

    operator fun minusAssign(item: T) {
        state -= item
        save()
    }

    fun remove(predicate: (T) -> Boolean): Boolean {
        val result = state.remove(predicate)
        if (result != null) save()
        return true
    }

    fun removeAll(predicate: (T) -> Boolean): Boolean {
        val result = state.removeAll(predicate = predicate)
        if (result) save()
        return result
    }

    fun replaceAll(items: List<T>) {
        state.replaceAll(items)
        save()
    }
}
