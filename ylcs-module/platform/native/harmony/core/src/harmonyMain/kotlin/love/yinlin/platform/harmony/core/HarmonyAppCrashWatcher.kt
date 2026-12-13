@file:OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.appevent.*
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

class HarmonyAppCrashWatcher private constructor(
    private val handle: HarmonyAppEventWatcherHandle,
    private val onCrash: (String) -> Unit,
) : AutoCloseable {
    private val closed = AtomicBoolean(false)

    override fun close() {
        if (!closed.compareAndSet(expectedValue = false, newValue = true)) return
        try { OH_HiAppEvent_RemoveWatcher(handle) }
        finally {
            OH_HiAppEvent_DestroyWatcher(handle)
            val _ = active.compareAndSet(this, null)
        }
    }

    companion object {
        private val active = AtomicReference<HarmonyAppCrashWatcher?>(null)

        fun subscribe(onCrash: (String) -> Unit): HarmonyAppCrashWatcher {
            val handle = checkNotNull(OH_HiAppEvent_CreateWatcher("RachelAppCrash")) { "Could not create the HiAppEvent watcher" }
            val subscription = HarmonyAppCrashWatcher(handle, onCrash)
            if (!active.compareAndSet(null, subscription)) {
                OH_HiAppEvent_DestroyWatcher(handle)
                error("The HiAppEvent crash watcher is already registered")
            }
            try {
                memScoped {
                    val names = alloc<CPointerVar<ByteVar>> { value = EVENT_APP_CRASH.cstr.ptr }
                    checkStatus("SetAppEventFilter", OH_HiAppEvent_SetAppEventFilter(handle, DOMAIN_OS, 1u, names.ptr, 1))
                }
                checkStatus("SetWatcherOnReceive", OH_HiAppEvent_SetWatcherOnReceive(handle, receive))
                checkStatus("AddWatcher", OH_HiAppEvent_AddWatcher(handle))
                return subscription
            }
            catch (error: Throwable) {
                subscription.close()
                throw error
            }
        }

        private fun checkStatus(operation: String, status: Int) {
            check(status == 0) { "HiAppEvent $operation failed ($status)" }
        }

        private val receive = staticCFunction { _: CPointer<ByteVar>?, groups: CPointer<HiAppEvent_AppEventGroup>?, count: UInt ->
            try {
                val subscription = active.load()
                if (subscription != null && groups != null) {
                    for (index in 0u ..< count) {
                        val group = groups[index.toLong()]
                        val events = group.appEventInfos ?: continue
                        for (eventIndex in 0u ..< group.infoLen) {
                            if (subscription.closed.load()) break
                            val json = events[eventIndex.toLong()].params?.toKString() ?: continue
                            subscription.onCrash(json)
                        }
                    }
                }
            }
            catch (error: Throwable) {
                HarmonyLog.error("RachelAppCrash", error.stackTraceToString())
            }
            Unit
        }
    }
}
