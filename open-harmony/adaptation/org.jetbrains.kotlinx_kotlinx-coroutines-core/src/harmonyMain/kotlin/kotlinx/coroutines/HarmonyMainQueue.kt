package kotlinx.coroutines

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.value
import platform.harmony.napi.napiIsMainThread
import platform.harmony.napi.napi_add_env_cleanup_hook
import platform.harmony.napi.napi_call_threadsafe_function
import platform.harmony.napi.napi_create_string_utf8
import platform.harmony.napi.napi_create_threadsafe_function
import platform.harmony.napi.napi_env
import platform.harmony.napi.napi_ok
import platform.harmony.napi.napi_release_threadsafe_function
import platform.harmony.napi.napi_threadsafe_function
import platform.harmony.napi.napi_tsfn_abort
import platform.harmony.napi.napi_tsfn_nonblocking
import platform.harmony.napi.napi_unref_threadsafe_function
import platform.harmony.napi.napi_value
import kotlin.coroutines.CoroutineContext

/** Installs the process main dispatcher from a native module's main-thread Node-API initializer. */
@InternalCoroutinesApi
public fun initializeHarmonyMainDispatcher(env: napi_env?): Boolean = env != null && HarmonyMainQueue.install(env)

internal object HarmonyMainQueue {
    private val lock = SynchronizedObject()
    private var binding: MainQueueBinding? = null
    private var installed = false

    fun install(env: napi_env): Boolean {
        if (!napiIsMainThread()) return false
        return synchronized(lock) {
            binding?.let { return@synchronized it.environment == env }
            val dispatcher = createFunction(env) ?: return@synchronized false
            if (napi_unref_threadsafe_function(env, dispatcher) != napi_ok ||
                napi_add_env_cleanup_hook(env, staticCFunction(::closeHarmonyMainQueue), env) != napi_ok) {
                napi_release_threadsafe_function(dispatcher, napi_tsfn_abort)
                return@synchronized false
            }
            binding = MainQueueBinding(env, dispatcher)
            installed = true
            true
        }
    }

    fun isCurrentThread(): Boolean = napiIsMainThread() && synchronized(lock) { binding != null }

    fun dispatch(context: CoroutineContext, block: Runnable) {
        val task = MainTask(context, block)
        val posted = synchronized(lock) {
            check(installed) { "Dispatchers.Main requires initialization from the OpenHarmony main-thread Node-API module" }
            val current = binding ?: return@synchronized false
            current.pending.addLast(task)
            // OpenHarmony can enqueue the signal before reporting a wakeup failure.
            if (napi_call_threadsafe_function(current.function, null, napi_tsfn_nonblocking) == napi_ok) true
            else {
                current.pending.removeLast()
                false
            }
        }
        if (!posted) task.reject()
    }

    fun close(env: napi_env) {
        val closing = synchronized(lock) {
            val current = binding ?: return
            if (current.environment != env) return
            binding = null
            current
        }
        napi_release_threadsafe_function(closing.function, napi_tsfn_abort)
        for (task in closing.pending) task.reject()
    }

    fun runNext(env: napi_env) {
        val task = synchronized(lock) {
            val current = binding ?: return
            if (current.environment != env) return
            current.pending.removeFirstOrNull()
        }
        task?.block?.run()
    }

    private fun createFunction(env: napi_env): napi_threadsafe_function? = memScoped {
        val name = alloc<CPointerVar<cnames.structs.napi_value__>>()
        val result = alloc<CPointerVar<cnames.structs.napi_threadsafe_function__>>()
        val label = "kotlinx.coroutines.Dispatchers.Main"
        if (napi_create_string_utf8(env, label, label.length.toULong(), name.ptr) != napi_ok) return@memScoped null
        val status = napi_create_threadsafe_function(env, null, null, name.value, 0uL, 1uL,
            null, null, null, staticCFunction(::runHarmonyMainTask), result.ptr)
        if (status == napi_ok) result.value else null
    }
}

private class MainQueueBinding(val environment: napi_env, val function: napi_threadsafe_function) {
    val pending = ArrayDeque<MainTask>()
}

private class MainTask(private val context: CoroutineContext, val block: Runnable) {
    fun reject() {
        context.cancel(CancellationException("The OpenHarmony main dispatcher rejected the task"))
        Dispatchers.IO.dispatch(context, block)
    }
}

@Suppress("UNUSED_PARAMETER")
private fun runHarmonyMainTask(env: napi_env?, callback: napi_value?, context: COpaquePointer?, data: COpaquePointer?) {
    if (env != null) HarmonyMainQueue.runNext(env)
}

private fun closeHarmonyMainQueue(data: COpaquePointer?) {
    data?.let { HarmonyMainQueue.close(it.reinterpret()) }
}
