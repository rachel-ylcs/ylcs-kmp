package love.yinlin.platform.harmony.arkts

import love.yinlin.platform.harmony.napi.*

fun HarmonyNapi.moveAbilityToBackground(context: ArkValue): HarmonyPromise<Unit> = promise(call(context, "moveAbilityToBackground")) {}

fun HarmonyNapi.startAbilityWithUri(context: ArkValue, action: String, uri: String): HarmonyPromise<Unit> {
    val want = objectValue()
    put(want, "action", string(action))
    put(want, "uri", string(uri))
    return promise(call(context, "startAbility", want)) {}
}
