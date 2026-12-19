package love.yinlin.concurrent

import kotlin.concurrent.atomics.ExperimentalAtomicApi

@OptIn(ExperimentalAtomicApi::class)
@PublishedApi
internal class AtomicLong(value: Long) : Atomic<Long> {
    val delegate = kotlin.concurrent.atomics.AtomicLong(value)

    override var value: Long get() = delegate.load()
        set(value) { delegate.store(value) }
    override fun exchange(update: Long): Long = delegate.exchange(update)
    override fun compareAndSet(expect: Long, update: Long): Boolean = delegate.compareAndSet(expect, update)
    override fun compareAndExchange(expect: Long, update: Long): Long = delegate.compareAndExchange(expect, update)
    override fun incrementAndGet(): Long = delegate.addAndFetch(1L)
    override fun decrementAndGet(): Long = delegate.addAndFetch(-1L)
}
