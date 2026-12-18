@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.napi

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.reinterpret
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.initializeHarmonyMainDispatcher
import kotlin.native.concurrent.ThreadLocal
import platform.harmony.napi.*
import platform.harmony.posix.pthread_self

class HarmonyNapi internal constructor(internal val raw: RawHarmonyNapi) {
    companion object {
        internal fun <T> withArkScope(raw: RawHarmonyNapi, block: HarmonyNapi.() -> T): T {
            val scope = HarmonyNapi(raw)
            return try { scope.block() }
            finally { scope.closeScope() }
        }
    }

    val runtime = ArkRuntime(raw)
    private var active = true

    internal fun closeScope() { active = false }

    private fun checkScope() {
        runtime.checkThread()
        check(active) { "The ArkTS handle scope is closed" }
    }

    internal fun wrap(handle: napi_value): ArkValue {
        checkScope()
        return ArkValue(this, handle)
    }

    internal fun unwrap(value: ArkValue): napi_value {
        checkScope()
        value.scope.checkScope()
        require(runtime.isSameEnvironment(value.scope.runtime)) { "The ArkTS value belongs to another environment" }
        return value.handle
    }

    fun retain(value: ArkValue): ArkReference = ArkReference(runtime, raw.retain(unwrap(value)))

    fun resolve(reference: ArkReference): ArkValue {
        checkScope()
        require(runtime.isSameEnvironment(reference.runtime))
        return wrap(reference.resolve())
    }

    fun module(name: String): ArkValue {
        checkScope()
        return wrap(raw.module(name))
    }

    fun module(name: String, moduleInfo: String): ArkValue {
        checkScope()
        return wrap(raw.value { napi_load_module_with_info(raw.env, name, moduleInfo, it) })
    }

    fun has(owner: ArkValue, name: String): Boolean = raw.has(unwrap(owner), name)

    fun property(owner: ArkValue, name: String): ArkValue = wrap(raw.property(unwrap(owner), name))

    fun put(owner: ArkValue, name: String, value: ArkValue) = raw.put(unwrap(owner), name, unwrap(value))

    fun same(first: ArkValue, second: ArkValue): Boolean = raw.same(unwrap(first), unwrap(second))

    fun nullable(value: ArkValue): ArkValue? = value.takeUnless { raw.isNullish(unwrap(it)) }

    fun isFunction(value: ArkValue): Boolean = raw.isFunction(unwrap(value))

    fun string(text: String): ArkValue {
        checkScope()
        return wrap(raw.string(text))
    }

    fun number(number: Int): ArkValue {
        checkScope()
        return wrap(raw.number(number))
    }

    fun number(number: Double): ArkValue {
        checkScope()
        return wrap(raw.number(number))
    }

    fun boolean(flag: Boolean): ArkValue {
        checkScope()
        return wrap(raw.boolean(flag))
    }

    fun objectValue(): ArkValue {
        checkScope()
        return wrap(raw.objectValue())
    }

    fun array(values: List<ArkValue>): ArkValue {
        checkScope()
        return wrap(raw.array(values.map(::unwrap)))
    }

    fun strings(values: List<String>): ArkValue {
        checkScope()
        return wrap(raw.strings(values))
    }

    fun readInt(value: ArkValue): Int = raw.readInt(unwrap(value))

    fun readDouble(value: ArkValue): Double = raw.readDouble(unwrap(value))

    fun readBoolean(value: ArkValue): Boolean = raw.readBoolean(unwrap(value))

    fun readString(value: ArkValue): String = raw.readString(unwrap(value))

    fun readStrings(value: ArkValue): List<String> = raw.readStrings(unwrap(value))

    fun construct(constructor: ArkValue, vararg arguments: ArkValue): ArkValue = wrap(raw.construct(unwrap(constructor), *arguments.map(::unwrap).toTypedArray()))

    fun call(owner: ArkValue, name: String, vararg arguments: ArkValue): ArkValue = wrap(raw.call(unwrap(owner), name, *arguments.map(::unwrap).toTypedArray()))

    fun function(name: String, arity: Int, action: HarmonyNapi.(List<ArkValue>) -> ArkValue?): ArkValue {
        checkScope()
        return wrap(createArkFunction(raw, name, arity, action))
    }

    fun export(owner: ArkValue, name: String, arity: Int, action: HarmonyNapi.(List<ArkValue>) -> ArkValue?) {
        put(owner, name, function(name, arity, action))
    }

    fun <T> withNativeValue(value: ArkValue, block: (COpaquePointer, COpaquePointer) -> T): T = block(raw.env, unwrap(value))

    fun unwrapNativeObject(value: ArkValue): COpaquePointer = raw.unwrapNativeObject(unwrap(value))
}
