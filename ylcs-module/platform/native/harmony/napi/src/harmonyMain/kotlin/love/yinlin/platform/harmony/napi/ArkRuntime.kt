package love.yinlin.platform.harmony.napi

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.initializeHarmonyMainDispatcher
import platform.harmony.napi.napiIsMainThread
import platform.harmony.posix.pthread_self

@OptIn(InternalCoroutinesApi::class, ExperimentalForeignApi::class)
class ArkRuntime internal constructor(internal val raw: RawHarmonyNapi) {
    private val thread = pthread_self()
    private val lifetime = ArkEnvironmentLifetime.from(raw)
    internal val job: Job get() = lifetime.job
    val isMainThread: Boolean get() = napiIsMainThread()

    fun isSameEnvironment(other: ArkRuntime): Boolean = lifetime === other.lifetime

    internal fun checkThread() {
        check(pthread_self() == thread) { "Use the ArkTS runtime on its owning thread" }
        check(lifetime.open) { "The ArkTS environment is closed" }
    }

    fun <T> withHandleScope(block: HarmonyNapi.() -> T): T {
        checkThread()
        return raw.withHandleScope { HarmonyNapi.withArkScope(this, block) }
    }

    fun onClose(action: () -> Unit) {
        checkThread()
        installCleanup(raw, action)
    }

    fun initializeMainDispatcher() {
        checkThread()
        check(initializeHarmonyMainDispatcher(raw.env)) { "Cannot initialize the Harmony main dispatcher" }
    }
}
