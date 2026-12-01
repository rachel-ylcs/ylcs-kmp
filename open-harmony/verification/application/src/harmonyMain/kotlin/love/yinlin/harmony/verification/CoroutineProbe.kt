package love.yinlin.harmony.verification

import kotlinx.atomicfu.locks.SynchronousMutex
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.Worker
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ObsoleteWorkersApi::class)
internal fun verifyCoroutines() {
    val caller = Worker.current.id
    runBlocking {
        withTimeout(10_000) {
            val channel = Channel<Int>(capacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
            channel.send(1)
            channel.send(2)
            check(channel.receive() == 2)
            channel.close()

            val lock = Mutex(locked = true)
            val dispatched = CompletableDeferred<Int>()
            val entered = CompletableDeferred<Unit>()
            val cancelled = CompletableDeferred<Unit>()
            val job = launch(Dispatchers.Default) {
                dispatched.complete(Worker.current.id)
                lock.withLock {
                    delay(20)
                    entered.complete(Unit)
                    try {
                        awaitCancellation()
                    }
                    finally {
                        cancelled.complete(Unit)
                    }
                }
            }
            check(dispatched.await() != caller)
            check(!entered.isCompleted)
            lock.unlock()
            entered.await()
            job.cancelAndJoin()
            check(job.isCancelled && cancelled.isCompleted)
            check(lock.tryLock())
            lock.unlock()

            val threadLock = SynchronousMutex()
            threadLock.lock()
            try {
                withContext(Dispatchers.IO) {
                    check(Worker.current.id != caller)
                    check(!threadLock.tryLock(20.milliseconds))
                }
            }
            finally {
                threadLock.unlock()
            }
            withContext(Dispatchers.IO) {
                check(threadLock.tryLock())
                threadLock.unlock()
            }
            check(Worker.current.id == caller)
        }
    }
}
