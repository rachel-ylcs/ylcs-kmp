package love.yinlin.foundation

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.napi.*

@OptIn(ExperimentalForeignApi::class)
actual open class PlatformContextProvider actual constructor(actual val rawContext: PlatformContext) {
    private var js: HarmonyNapi? = null
    private var reference: napi_ref? = null
    private var generation: Long = 0L

    val abilityBinding: Long? get() = if (reference == null) null else generation

    fun bindAbility(env: napi_env, context: napi_value): Long {
        check(napiIsMainThread()) { "Bind the UIAbilityContext on the ArkTS main thread" }
        check(reference == null) { "Detach the current UIAbilityContext before binding another one" }
        val engine = HarmonyNapi(env)
        reference = engine.retain(context)
        js = engine
        return ++generation
    }

    fun unbindAbility(binding: Long) {
        check(napiIsMainThread()) { "Unbind the UIAbilityContext on the ArkTS main thread" }
        if (abilityBinding != binding) return
        checkNotNull(js).release(checkNotNull(reference))
        reference = null
        js = null
    }

    fun <T> withAbilityContext(binding: Long, block: HarmonyNapi.(napi_value) -> T): T {
        check(napiIsMainThread()) { "Access the UIAbilityContext on the ArkTS main thread" }
        check(abilityBinding == binding) { "The UIAbilityContext has been detached" }
        val retained = checkNotNull(reference)
        return checkNotNull(js).withHandleScope { block(resolve(retained)) }
    }

    suspend fun <T> awaitAbilityPromise(binding: Long, start: HarmonyNapi.(napi_value) -> napi_value, read: HarmonyNapi.(napi_value?) -> T): T = withAbilityContext(binding) { context ->
        promise(start(context), read)
    }.await()
}
