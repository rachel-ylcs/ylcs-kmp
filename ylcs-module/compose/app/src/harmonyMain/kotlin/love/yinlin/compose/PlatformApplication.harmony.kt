@file:OptIn(InternalComposeUiApi::class)
package love.yinlin.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.writeHarmonyClipboardText
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import love.yinlin.coroutines.Coroutines
import love.yinlin.lazy.BaseLazyReference
import love.yinlin.exception.catchingDefault
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import love.yinlin.exception.throwSuppressed
import love.yinlin.foundation.PlatformContext
import love.yinlin.platform.harmony.arkts.moveAbilityToBackground
import love.yinlin.platform.harmony.arkts.initNativeResourceManager
import love.yinlin.platform.harmony.arkts.startAbilityWithUri
import love.yinlin.platform.harmony.core.HarmonyResourceManager
import love.yinlin.platform.harmony.napi.ArkRuntime
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi
import love.yinlin.platform.harmony.napi.HarmonyPromise
import love.yinlin.uri.HarmonyFileUri
import love.yinlin.uri.ImplicitUri
import love.yinlin.uri.Uri
import org.jetbrains.compose.resources.InternalResourceApi
import org.jetbrains.compose.resources.setHarmonyResourceManager

@Stable
actual abstract class PlatformApplication<out A : PlatformApplication<A>> actual constructor(
    self: BaseLazyReference<A>,
    context: PlatformContext,
) : Application<A>(self, context) {
    private val processScope = MainScope()
    private lateinit var processRuntime: ArkRuntime
    private var processClosed = false
    private var session: AbilitySession? = null
    private var windowOrientation: HarmonyNapiWindowOrientation? = null
    internal val windows = ApplicationWindowManager(this)

    internal val surface = HarmonyComposeSurface(context = {
        check(session != null) { "Attach the UIAbility before loading its XComponent" }
        this
    }) {
        val active = checkNotNull(session)
        CompositionLocalProvider(LocalHarmonyApplicationWindows provides active.windows) {
            ComposedLayout {
                BeginContent()
                Content()
                windows.Content()
            }
        }
    }

    fun openWindow(window: ApplicationWindow) = windows.open(window)

    @Composable
    open fun BeginContent() {}

    context(js: HarmonyNapi)
    internal fun attachAbility(context: ArkValue) {
        val active = AbilitySession(this, bindAbility(context))
        session = active
        throwSuppressed({ initPoolLater(active.scope) }, ::detachAbility)
    }

    internal fun detachAbility() {
        val active = session ?: return
        session = null
        cleaning({ destroySession(active) }) { unbindAbility(active.binding) }
    }

    private fun destroySession(active: AbilitySession) {
        cleaning({
            windows.close()
            surface.clearContent()
            surface.setForeground(false)
            surface.setWindowViewport(0, IntOffset.Zero)
        }) {
            cleaning(::destroyPoolBefore) {
                active.scope.cancel()
                cleaning(active.windows::releaseFactory, ::clearWindowOrientation)
            }
        }
    }

    context(js: HarmonyNapi)
    internal fun bindWindowOrientation(orientation: ArkValue?) {
        clearWindowOrientation()
        if (orientation == null) return
        val binding = HarmonyNapiWindowOrientation(js, orientation)
        throwClean({
            surface.bindWindowOrientation(binding)
            windowOrientation = binding
        }, binding::close)
    }

    private fun clearWindowOrientation() {
        surface.bindWindowOrientation(null)
        val previous = windowOrientation
        windowOrientation = null
        previous?.close()
    }

    internal fun surfaceFor(id: String): HarmonyComposeSurface? =
        if (id.startsWith(HarmonyApplicationWindows.COMPONENT_PREFIX)) session?.windows?.surface(id) else surface

    context(js: HarmonyNapi)
    internal fun bindWindowHost(host: ArkValue?) {
        session?.windows?.bind(host)
    }

    internal fun closeWindow(id: String) {
        session?.windows?.closeBySystem(id)
    }

    internal fun dispatchChildBack(id: String): Boolean = session?.windows?.dispatchBack(id) == true

    internal fun setForeground(value: Boolean) {
        surface.setForeground(value)
        session?.windows?.setForeground(value)
    }

    @OptIn(InternalResourceApi::class)
    private fun closeProcess() {
        if (processClosed) return
        processClosed = true
        cleaning(::detachAbility) {
            cleaning({
                cleaning({ cleaning(::destroyPool, processScope::cancel) }, surface::close)
            }) { setHarmonyResourceManager(null) }
        }
    }

    actual fun backHome() {
        session?.scope?.launch {
            callAbility { context -> moveAbilityToBackground(context) }
        }
    }

    actual suspend fun openUri(uri: String): Boolean = callAbility { context ->
        startAbilityWithUri(context, "ohos.want.action.viewData", uri)
    }

    actual suspend fun copyText(text: String): Boolean = catchingDefault(false) {
        writeHarmonyClipboardText(text)
        true
    }

    actual fun implicitFileUri(uri: Uri): ImplicitUri = HarmonyFileUri(
        provider = this,
        binding = checkNotNull(abilityBinding) { "No UIAbility is attached" },
        path = uri.toString()
    )

    private suspend fun callAbility(start: HarmonyNapi.(ArkValue) -> HarmonyPromise<Unit>): Boolean = Coroutines.main {
        val binding = abilityBinding ?: return@main false
        catchingDefault(false) {
            withAbilityContext(binding, start).await()
            abilityBinding == binding
        }
    }

    private class AbilitySession(application: PlatformApplication<*>, val binding: Long) {
        val scope = MainScope()
        val windows = HarmonyApplicationWindows(application, scope)
    }

    companion {
        @OptIn(InternalResourceApi::class)
        context(js: HarmonyNapi)
        internal fun attachApplication(
            context: ArkValue,
            applicationContext: ArkValue,
            application: PlatformApplication<*>?,
            createApplication: (PlatformContext) -> PlatformApplication<*>,
        ): PlatformApplication<*> {
            check(js.runtime.isMainThread) { "Attach the UIAbility on the ArkTS main thread" }
            application?.let {
                check(!it.processClosed) { "The HarmonyOS application has closed" }
                check(it.processRuntime.isSameEnvironment(js.runtime)) { "The ApplicationContext belongs to another ArkTS environment" }
                check(it.session == null) { "A UIAbility is already attached" }
            }
            val manager = checkNotNull(HarmonyResourceManager.initNativeResourceManager(js, js.property(context, "resourceManager"))) {
                "Cannot initialize the Ability resource manager"
            }
            setHarmonyResourceManager(manager)
            return application ?: throwSuppressed({
                createProcess(applicationContext, createApplication)
            }) { setHarmonyResourceManager(null) }
        }

        context(js: HarmonyNapi)
        private fun createProcess(
            context: ArkValue,
            createApplication: (PlatformContext) -> PlatformApplication<*>,
        ): PlatformApplication<*> {
            val reference = js.retain(context)
            var application: PlatformApplication<*>? = null
            return throwSuppressed({
                val instance = createApplication(PlatformContext(reference))
                application = instance
                instance.processRuntime = js.runtime
                instance.initApplication(instance.processScope)
                js.runtime.onClose(instance::closeProcess)
                instance
            }) {
                cleaning({ application?.closeProcess() }, reference::close)
            }
        }
    }
}
