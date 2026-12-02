package love.yinlin.harmony.verification

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.set
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.initializeHarmonyMainDispatcher
import platform.harmony.napi.napi_env
import platform.harmony.posix.getpid
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName
import kotlin.native.OsFamily
import kotlin.native.Platform

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class, InternalCoroutinesApi::class)
@CName("rachel_harmony_initialize_main_dispatcher")
fun rachelHarmonyInitializeMainDispatcher(env: napi_env?): Boolean = initializeHarmonyMainDispatcher(env)

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
@CName("rachel_ohos_probe")
fun rachelOhosProbe(errorBuffer: CPointer<ByteVar>?, capacity: Int): Int = try {
    check(Platform.osFamily == OsFamily.OHOS) { "Expected the OpenHarmony runtime" }
    verifyRuntime()
    verifyCoroutines()
    verifyHarmonyMain()
    val pid = getpid()
    verifyKotlinxLibraries(pid)
    verifyNativeFoundations()
    verifyComposeFoundations()
    verifyKtorClient()
    verifyKtorTls()
    verifySkiko()
    pid
}
catch (failure: Throwable) {
    copyProbeError(failure, errorBuffer, capacity)
    -1
}

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
@CName("rachel_ohos_draw_skiko")
fun rachelOhosDrawSkiko(surfaceId: ULong, width: Int, height: Int, errorBuffer: CPointer<ByteVar>?, capacity: Int): Int = try {
    drawSkikoFrame(surfaceId, width, height)
}
catch (failure: Throwable) {
    copyProbeError(failure, errorBuffer, capacity)
    -1
}

@OptIn(ExperimentalForeignApi::class)
private fun copyProbeError(failure: Throwable, errorBuffer: CPointer<ByteVar>?, capacity: Int) {
    if (errorBuffer == null || capacity <= 0) return
    val message = failure.stackTraceToString().encodeToByteArray()
    val length = minOf(message.size, capacity - 1)
    for (index in 0 ..< length) errorBuffer[index] = message[index]
    errorBuffer[length] = 0
}
