package love.yinlin.concurrent

import kotlin.concurrent.atomics.ExperimentalAtomicApi

@OptIn(ExperimentalAtomicApi::class)
@PublishedApi
internal class AtomicBoolean(value: Boolean) : Atomic<Boolean> {
    val delegate = kotlin.concurrent.atomics.AtomicBoolean(value)

    override var value: Boolean get() = delegate.load()
        set(value) { delegate.store(value) }
    override fun exchange(update: Boolean): Boolean = delegate.exchange(update)
    override fun compareAndSet(expect: Boolean, update: Boolean): Boolean = delegate.compareAndSet(expect, update)
    override fun compareAndExchange(expect: Boolean, update: Boolean): Boolean = delegate.compareAndExchange(expect, update)
    override fun incrementAndGet(): Boolean = throw IllegalStateException("AtomicBoolean can not be increment")
    override fun decrementAndGet(): Boolean = throw IllegalStateException("AtomicBoolean can not be decrement")
}
