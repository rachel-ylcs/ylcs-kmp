@file:OptIn(ExperimentalForeignApi::class, InternalComposeUiApi::class)
package love.yinlin.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.writeHarmonyClipboardText
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import love.yinlin.coroutines.Coroutines
import love.yinlin.extension.BaseLazyReference
import love.yinlin.extension.catchingDefault
import love.yinlin.foundation.PlatformContext
import love.yinlin.uri.HarmonyFileUri
import love.yinlin.uri.ImplicitUri
import love.yinlin.uri.Uri
import love.yinlin.platform.harmony.arkts.moveAbilityToBackground
import love.yinlin.platform.harmony.arkts.startAbilityWithUri
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi
import love.yinlin.platform.harmony.napi.HarmonyPromise

@Stable
actual abstract class PlatformApplication<out A : PlatformApplication<A>> actual constructor(
    self: BaseLazyReference<A>,
    context: PlatformContext,
) : Application<A>(self, context) {
    internal var abilityScope: CoroutineScope? = null
    internal val windows = ApplicationWindowManager(this)

    fun openWindow(window: ApplicationWindow) = windows.open(window)

    @Composable
    open fun BeginContent() {}

    actual fun backHome() {
        abilityScope?.launch {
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
}
