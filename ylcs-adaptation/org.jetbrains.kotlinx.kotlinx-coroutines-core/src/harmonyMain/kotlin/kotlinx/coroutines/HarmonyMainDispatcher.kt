package kotlinx.coroutines

import kotlin.coroutines.CoroutineContext

internal actual fun createMainDispatcher(default: CoroutineDispatcher): MainCoroutineDispatcher = HarmonyMainDispatcher(invokeImmediately = false)

internal class HarmonyMainDispatcher(private val invokeImmediately: Boolean) : MainCoroutineDispatcher() {
    override val immediate: MainCoroutineDispatcher = if (invokeImmediately) this else HarmonyMainDispatcher(true)

    override fun isDispatchNeeded(context: CoroutineContext): Boolean =
        !invokeImmediately || !HarmonyMainQueue.isCurrentThread()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        HarmonyMainQueue.dispatch(context, block)
    }

    override fun toString(): String = if (invokeImmediately) "Dispatchers.Main.immediate" else "Dispatchers.Main"
}
