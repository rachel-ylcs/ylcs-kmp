package love.yinlin.concurrent

import love.yinlin.exception.cleaning
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlinx.coroutines.sync.Mutex as CoroutinesMutex

inline value class Mutex private constructor(private val delegate: CoroutinesMutex) {
    constructor(locked: Boolean = false) : this(CoroutinesMutex(locked))

    val isLocked: Boolean get() = delegate.isLocked

    fun tryLock(): Boolean = delegate.tryLock()

    suspend fun lock() = delegate.lock()

    fun unlock() = delegate.unlock()

    @OptIn(ExperimentalContracts::class)
    suspend inline fun <R> with(block: () -> R): R {
        contract {
            callsInPlace(block, InvocationKind.EXACTLY_ONCE)
        }

        lock()

        return cleaning(block, ::unlock)
    }
}
