package love.yinlin.concurrent

import love.yinlin.exception.cleaning
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlinx.coroutines.sync.Semaphore as SyncSemaphore

inline value class Semaphore private constructor(@PublishedApi internal val delegate: SyncSemaphore) {
    constructor(permits: Int, acquiredPermits: Int = 0) : this(SyncSemaphore(permits, acquiredPermits))

    val availablePermits: Int get() = delegate.availablePermits

    suspend fun acquire() = delegate.acquire()

    fun tryAcquire(): Boolean = delegate.tryAcquire()

    fun release() = delegate.release()

    @OptIn(ExperimentalContracts::class)
    suspend inline fun <T> withPermit(action: () -> T): T {
        contract {
            callsInPlace(action, InvocationKind.EXACTLY_ONCE)
        }

        delegate.acquire()

        return cleaning(action, delegate::release)
    }
}
