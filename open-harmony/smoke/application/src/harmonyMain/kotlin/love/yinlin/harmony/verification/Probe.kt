package love.yinlin.harmony.verification

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.set
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.initializeHarmonyMainDispatcher
import org.jetbrains.compose.resources.InternalResourceApi
import org.jetbrains.compose.resources.initializeHarmonyResources
import org.jetbrains.skiko.InternalSkikoApi
import org.jetbrains.skiko.refreshHarmonySystemTheme
import platform.harmony.napi.napi_env
import platform.harmony.napi.napi_value
import platform.harmony.posix.getpid
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName
import kotlin.native.OsFamily
import kotlin.native.Platform

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class, InternalCoroutinesApi::class)
@CName("rachel_harmony_initialize_main_dispatcher")
fun rachelHarmonyInitializeMainDispatcher(env: napi_env?): Boolean = initializeHarmonyMainDispatcher(env)

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class, InternalResourceApi::class, InternalSkikoApi::class)
@CName("rachel_ohos_initialize_resources")
fun rachelOhosInitializeResources(env: napi_env?, resourceManager: napi_value?, errorBuffer: CPointer<ByteVar>?, capacity: Int): Boolean = try {
    check(initializeHarmonyResources(checkNotNull(env), checkNotNull(resourceManager))) { "Unable to initialize the Native Resource Manager" }
    check(refreshHarmonySystemTheme(env, resourceManager)) { "Unable to read the Ability color mode" }
    true
}
catch (failure: Throwable) {
    copyProbeError(failure, errorBuffer, capacity)
    false
}

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class, InternalSkikoApi::class)
@CName("rachel_ohos_refresh_theme")
fun rachelOhosRefreshTheme(env: napi_env?, resourceManager: napi_value?): Boolean = runCatching {
    refreshHarmonySystemTheme(checkNotNull(env), checkNotNull(resourceManager))
}.getOrDefault(false)

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
@CName("rachel_ohos_probe")
fun rachelOhosProbe(errorBuffer: CPointer<ByteVar>?, capacity: Int): Int = try {
    check(Platform.osFamily == OsFamily.OHOS) { "Expected the OpenHarmony runtime" }
    verifyHarmonyResources()
    verifySkiko()
    getpid()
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
