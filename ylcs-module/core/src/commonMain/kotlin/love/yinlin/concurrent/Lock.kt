package love.yinlin.concurrent

import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.internal.SynchronizedObject
import kotlinx.coroutines.internal.synchronized as sync

@OptIn(InternalCoroutinesApi::class)
inline value class Lock private constructor(@PublishedApi internal val delegate: SynchronizedObject) {
    constructor() : this(SynchronizedObject())

    inline fun <R> synchronized(block: () -> R) = sync(delegate, block)
}
