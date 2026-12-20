package love.yinlin.foundation

import love.yinlin.platform.harmony.napi.ArkReference
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi
import love.yinlin.platform.harmony.napi.promise

actual open class PlatformContextProvider actual constructor(actual val rawContext: PlatformContext) {
    private var reference: ArkReference? = null
    private var generation = 0L

    val abilityBinding: Long? get() = if (reference == null) null else generation

    context(scope: HarmonyNapi)
    fun bindAbility(context: ArkValue): Long {
        check(scope.runtime.isMainThread) { "Bind the UIAbilityContext on the ArkTS main thread" }
        check(reference == null) { "Detach the current UIAbilityContext before binding another one" }
        reference = scope.retain(context)
        return ++generation
    }

    fun unbindAbility(binding: Long) {
        if (abilityBinding != binding) return
        checkNotNull(reference).close()
        reference = null
    }

    fun <T> withAbilityContext(binding: Long, block: HarmonyNapi.(ArkValue) -> T): T {
        check(abilityBinding == binding) { "The UIAbilityContext has been detached" }
        return checkNotNull(reference).withValue(block)
    }

    suspend fun <T> awaitAbilityPromise(binding: Long, start: HarmonyNapi.(ArkValue) -> ArkValue, read: HarmonyNapi.(ArkValue?) -> T): T = withAbilityContext(binding) { context ->
        promise(start(context), read)
    }.await()
}
