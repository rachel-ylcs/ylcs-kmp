package love.yinlin.concurrent

import kotlin.concurrent.atomics.ExperimentalAtomicApi

@OptIn(ExperimentalAtomicApi::class)
@PublishedApi
internal class AtomicInt(value: Int) : Atomic<Int> {
    val delegate = kotlin.concurrent.atomics.AtomicInt(value)

    override var value: Int get() = delegate.load()
        set(value) { delegate.store(value) }
    override fun exchange(update: Int): Int = delegate.exchange(update)
    override fun compareAndSet(expect: Int, update: Int): Boolean = delegate.compareAndSet(expect, update)
    override fun compareAndExchange(expect: Int, update: Int): Int = delegate.compareAndExchange(expect, update)
    override fun incrementAndGet(): Int = delegate.addAndFetch(1)
    override fun decrementAndGet(): Int = delegate.addAndFetch(-1)
}
