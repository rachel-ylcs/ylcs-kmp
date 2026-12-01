package love.yinlin.harmony.verification

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.set
import platform.harmony.posix.getpid
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName
import kotlin.native.OsFamily
import kotlin.native.Platform

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
@CName("rachel_ohos_probe")
fun rachelOhosProbe(errorBuffer: CPointer<ByteVar>?, capacity: Int): Int = try {
    check(Platform.osFamily == OsFamily.OHOS) { "Expected the OpenHarmony runtime" }
    verifyRuntime()
    verifyCoroutines()
    val pid = getpid()
    verifyKotlinxLibraries(pid)
    pid
}
catch (failure: Throwable) {
    if (errorBuffer != null && capacity > 0) {
        val message = failure.stackTraceToString().encodeToByteArray()
        val length = minOf(message.size, capacity - 1)
        for (index in 0 ..< length) errorBuffer[index] = message[index]
        errorBuffer[length] = 0
    }
    -1
}
