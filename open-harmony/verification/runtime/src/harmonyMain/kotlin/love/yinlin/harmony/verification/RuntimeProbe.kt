package love.yinlin.harmony.verification

import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

@OptIn(ObsoleteWorkersApi::class, NativeRuntimeApi::class)
fun verifyRuntime() {
    val worker = Worker.start()
    try {
        val result = worker.execute(TransferMode.SAFE, { IntArray(32) { it } }) { values ->
            try {
                error("probe")
            }
            catch (failure: IllegalStateException) {
                check(failure.message == "probe")
                values.sum()
            }
        }.result
        check(result == 496)
        GC.collect()
    }
    finally {
        worker.requestTermination().result
    }
}
