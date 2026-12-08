@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, androidx.compose.ui.InternalComposeUiApi::class)

package love.yinlin.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.platform.writeHarmonyClipboardText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import love.yinlin.coroutines.Coroutines
import love.yinlin.extension.BaseLazyReference
import love.yinlin.extension.catchingDefault
import love.yinlin.foundation.PlatformContext
import love.yinlin.uri.HarmonyFileUri
import love.yinlin.uri.ImplicitUri
import love.yinlin.uri.Uri
import platform.harmony.napi.*

@Stable
actual abstract class PlatformApplication<out A : PlatformApplication<A>> actual constructor(
    self: BaseLazyReference<A>,
    context: PlatformContext,
) : Application<A>(self, context) {
    constructor(self: BaseLazyReference<A>) : this(self, PlatformContext.Instance)

    internal var abilityScope: CoroutineScope? = null
    internal val windows = ApplicationWindowManager(this)

    fun openWindow(window: ApplicationWindow) = windows.open(window)

    @Composable
    open fun BeginContent() {}

    actual fun backHome() {
        abilityScope?.launch {
            callAbility { context -> call(context, "moveAbilityToBackground") }
        }
    }

    actual suspend fun openUri(uri: String): Boolean = callAbility { context ->
        val want = objectValue()
        put(want, "action", string("ohos.want.action.viewData"))
        put(want, "uri", string(uri))
        call(context, "startAbility", want)
    }

    actual suspend fun copyText(text: String): Boolean = catchingDefault(false) {
        writeHarmonyClipboardText(text)
        true
    }

    actual fun implicitFileUri(uri: Uri): ImplicitUri = HarmonyFileUri(checkNotNull(ability) { "No UIAbility is attached" }, uri.toString())

    private suspend fun callAbility(start: HarmonyNapi.(napi_value) -> napi_value): Boolean = Coroutines.main {
        val active = ability ?: return@main false
        catchingDefault(false) { active.awaitPromise(start) { true } }
    }
}
