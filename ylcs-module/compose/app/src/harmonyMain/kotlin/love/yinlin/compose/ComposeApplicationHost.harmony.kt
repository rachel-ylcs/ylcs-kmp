@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, org.jetbrains.compose.resources.InternalResourceApi::class)

package love.yinlin.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.IntOffset
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.staticCFunction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import love.yinlin.extension.cleaning
import love.yinlin.foundation.PlatformContext
import org.jetbrains.compose.resources.initializeHarmonyResources
import platform.harmony.napi.HarmonyNapi
import platform.harmony.napi.napiIsMainThread
import platform.harmony.napi.napi_add_env_cleanup_hook
import platform.harmony.napi.napi_env
import platform.harmony.napi.napi_value

/** Owns the process application and the currently attached UIAbility. */
class ComposeApplicationHost(private val createApplication: (PlatformContext) -> PlatformApplication<*>) : AutoCloseable {
    private var processApplication: ProcessApplication? = null
    private var session: Session? = null
    private var windowOrientation: HarmonyNapiWindowOrientation? = null
    private var closed = false

    val surface = HarmonyComposeSurface(
        context = { checkNotNull(session) { "Create the Compose application before loading its XComponent" }.application },
        content = {
            val active = checkNotNull(session)
            CompositionLocalProvider(LocalHarmonyApplicationWindows provides active.windows) {
                active.application.ComposedLayout {
                    active.application.BeginContent()
                    active.application.Content()
                    active.application.windows.Content()
                }
            }
        },
    )

    internal fun attachAbility(env: napi_env, context: napi_value, applicationContext: napi_value) {
        check(napiIsMainThread()) { "Attach the UIAbility on the ArkTS main thread" }
        check(!closed) { "The Compose application host has closed" }
        check(session == null) { "A Compose application is already attached" }
        val resources = HarmonyNapi(env).property(context, "resourceManager")
        check(initializeHarmonyResources(env, resources)) { "Cannot initialize the Ability resource manager" }
        val active = Session(getOrCreateApplication(env, applicationContext), env, context)
        session = active
        active.application.abilityScope = active.scope

        try {
            active.application.initPoolLater(active.scope)
        }
        catch (failure: Throwable) {
            try {
                detachAbility()
            }
            catch (cleanup: Throwable) {
                failure.addSuppressed(cleanup)
            }
            throw failure
        }
    }

    private fun getOrCreateApplication(env: napi_env, context: napi_value): PlatformApplication<*> {
        processApplication?.let { active ->
            check(active.env == env) { "The ApplicationContext belongs to another ArkTS environment" }
            return active.application
        }

        val js = HarmonyNapi(env)
        val contextReference = js.retain(context)
        val scope = MainScope()
        val hostReference = StableRef.create(this)
        var application: PlatformApplication<*>? = null
        try {
            val instance = createApplication(PlatformContext(js, contextReference))
            application = instance
            instance.initApplication(scope)
            val active = ProcessApplication(env, instance, scope)
            js.checkStatus(napi_add_env_cleanup_hook(env, closeApplicationHost, hostReference.asCPointer()))
            processApplication = active
            return instance
        }
        catch (failure: Throwable) {
            // initApplication can already have published the instance to the application's LazyReference.
            try {
                cleaning({
                    scope.cancel()
                    application?.destroyPool()
                }) {
                    cleaning({ cleaning(hostReference::dispose) { js.release(contextReference) } }, ::close)
                }
            }
            catch (cleanup: Throwable) {
                failure.addSuppressed(cleanup)
            }
            throw failure
        }
    }

    internal fun detachAbility() {
        val active = session ?: return
        session = null
        cleaning({ destroySession(active) }) { active.application.unbindAbility(active.abilityBinding) }
    }

    private fun destroySession(active: Session) {
        val application = active.application
        cleaning({
            application.windows.close()
            surface.clearContent()
            surface.setForeground(false)
            surface.setWindowViewport(0, IntOffset.Zero)
        }) {
            cleaning(application::destroyPoolBefore) {
                active.scope.cancel()
                application.abilityScope = null
                cleaning(active.windows::releaseFactory, ::clearWindowOrientation)
            }
        }
    }

    internal fun bindWindowOrientation(env: napi_env, orientation: napi_value?) {
        clearWindowOrientation()
        if (orientation == null) return
        val binding = HarmonyNapiWindowOrientation(env, orientation)
        try {
            surface.bindWindowOrientation(binding)
            windowOrientation = binding
        }
        catch (failure: Throwable) {
            binding.close()
            throw failure
        }
    }

    private fun clearWindowOrientation() {
        surface.bindWindowOrientation(null)
        val previous = windowOrientation
        windowOrientation = null
        previous?.close()
    }

    internal fun surfaceFor(id: String): HarmonyComposeSurface? =
        if (id.startsWith(HarmonyApplicationWindows.ComponentPrefix)) session?.windows?.surface(id) else surface

    internal fun bindWindowHost(env: napi_env, host: napi_value?) {
        session?.windows?.bind(env, host)
    }

    internal fun closeWindow(id: String) {
        session?.windows?.closeBySystem(id)
    }

    internal fun dispatchChildBack(id: String): Boolean = session?.windows?.dispatchBack(id) == true

    internal fun setForeground(value: Boolean) {
        surface.setForeground(value)
        session?.windows?.setForeground(value)
    }

    override fun close() {
        if (closed) return
        closed = true
        cleaning(::detachAbility) {
            val active = processApplication
            processApplication = null
            cleaning({
                if (active != null) cleaning(active.application::destroyPool, active.scope::cancel)
            }, surface::close)
        }
    }

    private class ProcessApplication(val env: napi_env, val application: PlatformApplication<*>, val scope: CoroutineScope)

    private class Session(val application: PlatformApplication<*>, env: napi_env, abilityContext: napi_value) {
        val scope = MainScope()
        val windows = HarmonyApplicationWindows(application, scope)
        val abilityBinding = application.bindAbility(env, abilityContext)
    }
}

private val closeApplicationHost = staticCFunction { data: COpaquePointer? ->
    val host = data?.asStableRef<ComposeApplicationHost>()
    if (host != null) {
        try {
            cleaning({ host.get().close() }, host::dispose)
        }
        catch (failure: Throwable) {
            println("Could not close the Harmony application host: ${failure.stackTraceToString()}")
        }
    }
}
