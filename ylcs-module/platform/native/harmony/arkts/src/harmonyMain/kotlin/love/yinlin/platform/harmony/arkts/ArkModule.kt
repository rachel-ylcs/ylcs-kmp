package love.yinlin.platform.harmony.arkts

import love.yinlin.platform.harmony.napi.*

class ArkModule private constructor(private val exports: ArkReference) : AutoCloseable {
    fun <T> withExports(block: HarmonyNapi.(ArkValue) -> T): T = exports.withValue(block)

    override fun close() = exports.close()

    companion object {
        fun load(runtime: ArkRuntime, source: ArkModuleSource, vararg requiredFunctions: String): ArkModule = runtime.withHandleScope {
            val exports = loadArkExports(source)
            for (name in requiredFunctions) {
                check(isFunction(property(exports, name))) { "Missing callable ArkTS export '$name' in $source" }
            }
            ArkModule(retain(exports))
        }
    }
}
