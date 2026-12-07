package love.yinlin.foundation

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.napi.napiIsMainThread
import platform.harmony.napi.napi_env
import platform.harmony.napi.napi_value

actual open class PlatformContextProvider actual constructor(actual val rawContext: PlatformContext) {
    /** 当前宿主的 Ability 上下文，由宿主在 ArkTS 主线程上绑定和解绑。 */
    var ability: HarmonyAbilityContext? = null
        private set

    @OptIn(ExperimentalForeignApi::class)
    fun bindAbility(env: napi_env, context: napi_value): HarmonyAbilityContext {
        check(napiIsMainThread()) { "Bind the UIAbilityContext on the ArkTS main thread" }
        check(ability == null) { "Detach the current UIAbilityContext before binding another one" }
        return HarmonyAbilityContext(env, context).also { ability = it }
    }

    @OptIn(ExperimentalForeignApi::class)
    fun unbindAbility(context: HarmonyAbilityContext) {
        check(napiIsMainThread()) { "Unbind the UIAbilityContext on the ArkTS main thread" }
        if (ability !== context) return
        context.release()
        ability = null
    }
}
