package love.yinlin.concurrent

import love.yinlin.exception.cleaning
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlinx.coroutines.sync.Semaphore as SyncSemaphore

class Semaphore(permits: Int, acquiredPermits: Int = 0) {
    @PublishedApi
    internal val obj = SyncSemaphore(permits, acquiredPermits)

    val availablePermits: Int get() = obj.availablePermits

    suspend fun acquire() = obj.acquire()

    fun tryAcquire(): Boolean = obj.tryAcquire()

    fun release() = obj.release()

    @OptIn(ExperimentalContracts::class)
    suspend inline fun <T> withPermit(action: () -> T): T {
        contract {
            callsInPlace(action, InvocationKind.EXACTLY_ONCE)
        }

        obj.acquire()
        return cleaning(action, obj::release)
    }
}
