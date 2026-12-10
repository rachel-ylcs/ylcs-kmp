package love.yinlin.platform.harmony.napi

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException

class HarmonyPromise<T> internal constructor(private val result: CompletableDeferred<T>) {
    fun cancel() { result.cancel() }

    suspend fun await(): T = try { result.await() }
    catch (failure: CancellationException) {
        result.cancel()
        throw failure
    }
}

fun <T> HarmonyNapi.promise(value: ArkValue, read: HarmonyNapi.(ArkValue?) -> T): HarmonyPromise<T> {
    val result = CompletableDeferred<T>(runtime.job)

    return try {
        val resolve = function("resolve", 1) { args ->
            if (result.isActive) {
                try { result.complete(read(nullable(args[0]))) }
                catch (failure: Throwable) { result.completeExceptionally(failure) }
            }
            null
        }

        val reject = function("reject", 1) { args ->
            if (result.isActive) {
                val message = runCatching { readString(property(args[0], "message")) }.getOrElse {
                    runCatching { readString(args[0]) }.getOrNull()
                }
                result.completeExceptionally(IOException(message ?: "The ArkTS promise was rejected"))
            }
            null
        }

        call(value, "then", resolve, reject)
        HarmonyPromise(result)
    }
    catch (failure: Throwable) {
        result.cancel()
        throw failure
    }
}
