@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, org.jetbrains.compose.resources.InternalResourceApi::class)

package love.yinlin.compose

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import love.yinlin.extension.cleaning
import love.yinlin.foundation.HarmonyAbilityContext
import org.jetbrains.compose.resources.initializeHarmonyResources
import platform.harmony.napi.HarmonyNapi
import platform.harmony.napi.napi_env
import platform.harmony.napi.napi_value

/** Native half of ComposeAbility. Owns one application instance for the lifetime of a UIAbility. */
class ComposeApplicationHost(private val createApplication: () -> PlatformApplication<*>) : AutoCloseable {
    private var session: Session? = null
    private var windowOrientation: HarmonyNapiWindowOrientation? = null

    val surface = HarmonyComposeSurface(
        context = { checkNotNull(session) { "Create the Compose application before loading its XComponent" }.application },
        content = {
            val active = checkNotNull(session)
            LaunchedEffect(active) {
                if (!active.contentStarted) {
                    active.contentStarted = true
                    active.application.initPoolLater(active.scope)
                }
            }
            CompositionLocalProvider(LocalHarmonyApplicationWindows provides active.windows) {
                active.application.ComposedLayout {
                    active.application.BeginContent()
                    active.application.Content()
                    active.application.windows.Content()
                }
            }
        },
    )

    fun create(env: napi_env, context: napi_value) {
        check(session == null) { "A Compose application is already attached" }
        val resources = HarmonyNapi(env).property(context, "resourceManager")
        check(initializeHarmonyResources(env, resources)) { "Cannot initialize the Ability resource manager" }
        val application = createApplication()
        val active = Session(application, application.bindAbility(env, context))
        session = active
        application.abilityScope = active.scope

        try {
            application.initApplication(active.scope)
        }
        catch (failure: Throwable) {
            try {
                destroy()
            }
            catch (cleanup: Throwable) {
                failure.addSuppressed(cleanup)
            }
            throw failure
        }
    }

    fun destroy() {
        val active = session ?: return
        session = null
        active.application.windows.close()
        surface.clearContent()
        surface.setForeground(false)
        surface.setWindowViewport(0, IntOffset.Zero)
        val application = active.application

        cleaning(application::destroyPoolBefore) {
            active.scope.cancel()
            application.abilityScope = null
            cleaning(application::destroyPool) {
                cleaning(active.windows::releaseFactory) {
                    cleaning(::clearWindowOrientation) { application.unbindAbility(active.ability) }
                }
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

    override fun close() = cleaning(::destroy, surface::close)

    private class Session(val application: PlatformApplication<*>, val ability: HarmonyAbilityContext) {
        val scope = MainScope()
        val windows = HarmonyApplicationWindows(application, scope)
        var contentStarted = false
    }
}
