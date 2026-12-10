@file:OptIn(ExperimentalForeignApi::class, InternalResourceApi::class)
package love.yinlin.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.IntOffset
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.reinterpret
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import love.yinlin.extension.cleaning
import love.yinlin.foundation.PlatformContext
import love.yinlin.platform.harmony.napi.ArkRuntime
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi
import org.jetbrains.compose.resources.InternalResourceApi
import org.jetbrains.compose.resources.initializeHarmonyResources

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

    internal fun attachAbility(js: HarmonyNapi, context: ArkValue, applicationContext: ArkValue) {
        check(js.runtime.isMainThread) { "Attach the UIAbility on the ArkTS main thread" }
        check(!closed) { "The Compose application host has closed" }
        check(session == null) { "A Compose application is already attached" }
        val resources = js.property(context, "resourceManager")

        js.withNativeValue(resources) { env, value ->
            check(initializeHarmonyResources(env.reinterpret(), value.reinterpret())) { "Cannot initialize the Ability resource manager" }
        }

        val active = Session(getOrCreateApplication(js, applicationContext), js, context)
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

    private fun getOrCreateApplication(js: HarmonyNapi, context: ArkValue): PlatformApplication<*> {
        processApplication?.let { active ->
            check(active.runtime.isSameEnvironment(js.runtime)) { "The ApplicationContext belongs to another ArkTS environment" }
            return active.application
        }

        val contextReference = js.retain(context)
        val scope = MainScope()
        var application: PlatformApplication<*>? = null

        try {
            val instance = createApplication(PlatformContext(contextReference))
            application = instance
            instance.initApplication(scope)
            val active = ProcessApplication(js.runtime, instance, scope)
            js.runtime.onClose(::close)
            processApplication = active
            return instance
        }
        catch (failure: Throwable) {
            try {
                cleaning({
                    scope.cancel()
                    application?.destroyPool()
                }) {
                    cleaning(contextReference::close, ::close)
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
        cleaning({ destroySession(active) }) {
            active.application.unbindAbility(active.abilityBinding)
        }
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

    internal fun bindWindowOrientation(js: HarmonyNapi, orientation: ArkValue?) {
        clearWindowOrientation()
        if (orientation == null) return
        val binding = HarmonyNapiWindowOrientation(js, orientation)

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

    internal fun surfaceFor(id: String): HarmonyComposeSurface? = if (id.startsWith(HarmonyApplicationWindows.ComponentPrefix)) session?.windows?.surface(id) else surface

    internal fun bindWindowHost(js: HarmonyNapi, host: ArkValue?) {
        session?.windows?.bind(js, host)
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

    private class ProcessApplication(val runtime: ArkRuntime, val application: PlatformApplication<*>, val scope: CoroutineScope)

    private class Session(val application: PlatformApplication<*>, js: HarmonyNapi, abilityContext: ArkValue) {
        val scope = MainScope()
        val windows = HarmonyApplicationWindows(application, scope)
        val abilityBinding = application.bindAbility(js, abilityContext)
    }
}
