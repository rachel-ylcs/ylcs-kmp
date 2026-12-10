package love.yinlin.compose

import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi
import love.yinlin.platform.harmony.napi.promise

internal class HarmonyWindowFactory(scope: HarmonyNapi, host: ArkValue) : AutoCloseable {
    private val js = scope.runtime
    private val reference = scope.retain(host)

    suspend fun open(id: String, options: HarmonyWindowOptions): Int = js.withHandleScope {
        val pending = call(
            resolve(reference), "open", string(id), number(options.widthDp ?: 0), number(options.heightDp),
            number(options.bottomMarginDp), boolean(options.transparent), boolean(options.touchable), boolean(options.focusable),
        )
        promise(pending) { readInt(checkNotNull(it)) }
    }.await()

    fun closeWindow(id: String) {
        js.withHandleScope { call(resolve(reference), "close", string(id)) }
    }

    override fun close() = reference.close()
}
