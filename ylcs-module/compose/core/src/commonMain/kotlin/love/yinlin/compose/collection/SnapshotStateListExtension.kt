package love.yinlin.compose.collection

import androidx.compose.runtime.snapshots.SnapshotStateList

inline fun <T : Any> SnapshotStateList<T>.remove(predicate: (T) -> Boolean): T? {
    val index = this.indexOfFirst(predicate)
    return if (index != -1) this.removeAt(index) else null
}
