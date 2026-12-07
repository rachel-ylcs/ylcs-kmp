@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.compose

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import love.yinlin.extension.cleaning
import love.yinlin.foundation.HarmonyAbilityContext
import platform.harmony.napi.napi_env
import platform.harmony.napi.napi_value

/** Native half of ComposeAbility. Owns one application instance for the lifetime of a UIAbility. */
class ComposeApplicationHost(private val createApplication: () -> PlatformApplication<*>) : AutoCloseable {
    private var session: Session? = null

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
            active.application.ComposedLayout {
                active.application.BeginContent()
                active.application.Content()
            }
        },
    )

    fun create(env: napi_env, context: napi_value) {
        check(session == null) { "A Compose application is already attached" }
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
        surface.clearContent()
        surface.setForeground(false)
        surface.setWindowViewport(0, IntOffset.Zero)
        val application = active.application

        cleaning(application::destroyPoolBefore) {
            active.scope.cancel()
            application.abilityScope = null
            cleaning(application::destroyPool) { application.unbindAbility(active.ability) }
        }
    }

    override fun close() = cleaning(::destroy, surface::close)

    private class Session(val application: PlatformApplication<*>, val ability: HarmonyAbilityContext) {
        val scope = MainScope()
        var contentStarted = false
    }
}
