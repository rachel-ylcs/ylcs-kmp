package love.yinlin.concurrent

import kotlin.concurrent.atomics.ExperimentalAtomicApi

@OptIn(ExperimentalAtomicApi::class)
@PublishedApi
internal class AtomicValue<T>(value: T) : Atomic<T> {
    val delegate = kotlin.concurrent.atomics.AtomicReference(value)

    override var value: T get() = delegate.load()
        set(value) { delegate.store(value) }
    override fun exchange(update: T): T = delegate.exchange(update)
    override fun compareAndSet(expect: T, update: T): Boolean = delegate.compareAndSet(expect, update)
    override fun compareAndExchange(expect: T, update: T): T = delegate.compareAndExchange(expect, update)
    override fun incrementAndGet(): T = throw IllegalStateException("Atomic T can not be increment")
    override fun decrementAndGet(): T = throw IllegalStateException("Atomic T can not be decrement")
}
