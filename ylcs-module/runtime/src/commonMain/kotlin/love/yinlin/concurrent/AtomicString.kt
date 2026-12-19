package love.yinlin.concurrent

import kotlin.concurrent.atomics.ExperimentalAtomicApi

@OptIn(ExperimentalAtomicApi::class)
@PublishedApi
internal class AtomicString(value: String) : Atomic<String> {
    private val delegate = kotlin.concurrent.atomics.AtomicReference(value)

    override var value: String get() = delegate.load()
        set(value) { delegate.store(value) }
    override fun exchange(update: String): String = delegate.exchange(update)
    override fun compareAndSet(expect: String, update: String): Boolean = delegate.compareAndSet(expect, update)
    override fun compareAndExchange(expect: String, update: String): String = delegate.compareAndExchange(expect, update)
    override fun incrementAndGet(): String = throw IllegalStateException("AtomicString can not be increment")
    override fun decrementAndGet(): String = throw IllegalStateException("AtomicString can not be decrement")
}
