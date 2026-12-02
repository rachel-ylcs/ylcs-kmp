package love.yinlin.harmony.verification

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import platform.harmony.napi.napiIsMainThread

@OptIn(ExperimentalForeignApi::class)
internal fun verifyHarmonyMain() = runBlocking {
    withTimeout(10_000) {
        check(!napiIsMainThread()) { "The probe must leave the ArkUI thread available for callbacks" }
        val main = Dispatchers.Main
        withContext(Dispatchers.Default) {
            check(!napiIsMainThread() && main.immediate.isDispatchNeeded(coroutineContext))
            withContext(main) {
                check(napiIsMainThread()) { "Dispatchers.Main did not reach the ArkUI thread" }
                check(main.isDispatchNeeded(coroutineContext) && !main.immediate.isDispatchNeeded(coroutineContext))

                var entered = 0
                val queued = buildList {
                    repeat(16) { index ->
                        add(launch(main) {
                            check(napiIsMainThread() && entered == index) { "Dispatchers.Main did not preserve queue order" }
                            entered++
                        })
                    }
                }
                check(entered == 0) { "Dispatchers.Main ran a queued task inline" }
                queued.joinAll()
                check(entered == queued.size)

                withContext(main.immediate) {
                    check(napiIsMainThread())
                    yield()
                    check(napiIsMainThread()) { "Main.immediate lost its thread after yield" }
                    delay(20)
                    check(napiIsMainThread()) { "Main.immediate lost its thread after delay" }
                }

                val waiting = CompletableDeferred<Unit>()
                val cancelledOnMain = CompletableDeferred<Boolean>()
                val child = launch {
                    waiting.complete(Unit)
                    try {
                        awaitCancellation()
                    }
                    finally {
                        cancelledOnMain.complete(napiIsMainThread())
                    }
                }
                waiting.await()
                withContext(Dispatchers.Default) { child.cancelAndJoin() }
                check(cancelledOnMain.await()) { "Cancellation cleanup did not execute on Main" }
            }
        }
    }
}
