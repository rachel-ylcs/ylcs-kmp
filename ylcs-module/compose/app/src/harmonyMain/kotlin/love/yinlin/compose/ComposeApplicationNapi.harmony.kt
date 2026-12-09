@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.compose

import androidx.compose.ui.unit.IntOffset
import kotlinx.cinterop.*
import platform.harmony.napi.*

/** Installs the ArkTS lifecycle and viewport functions on a native module's exports. */
fun ComposeApplicationHost.install(env: napi_env, exports: napi_value) = memScoped {
    surface.register(env, exports, this@install::surfaceFor)
    val js = HarmonyNapi(env)
    val host = StableRef.create(this@install)
    try {
        js.checkStatus(napi_add_finalizer(env, exports, host.asCPointer(), disposeHostReference, null, null))
    }
    catch (failure: Throwable) {
        host.dispose()
        throw failure
    }
    val methods = mapOf(
        "attachAbility" to attachAbilityCallback,
        "detachAbility" to detachAbilityCallback,
        "setForeground" to foregroundCallback,
        "setViewport" to viewportCallback,
        "bindWindowOrientation" to windowOrientationCallback,
        "bindWindowHost" to windowHostCallback,
        "notifyWindowClosed" to windowClosedCallback,
        "dispatchChildBack" to childBackCallback,
        "dispatchBack" to backCallback,
        "notifyMemoryPressure" to memoryCallback,
    )
    val properties = allocArray<napi_property_descriptor>(methods.size)
    methods.entries.forEachIndexed { index, (name, callback) ->
        properties[index].utf8name = name.cstr.getPointer(this)
        properties[index].method = callback
        properties[index].attributes = napi_default
        properties[index].data = host.asCPointer()
    }
    js.checkStatus(napi_define_properties(env, exports, methods.size.toULong(), properties))
}

private val disposeHostReference = staticCFunction { _: napi_env?, data: COpaquePointer?, _: COpaquePointer? ->
    data?.asStableRef<ComposeApplicationHost>()?.dispose()
    Unit
}

private val attachAbilityCallback = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    applicationCallback(env, info, 2) { host, args ->
        host.attachAbility(this.env, checkNotNull(args[0]), checkNotNull(args[1]))
        null
    }
}

private val detachAbilityCallback = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    applicationCallback(env, info, 0) { host, _ ->
        host.detachAbility()
        null
    }
}

private val foregroundCallback = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    applicationCallback(env, info, 1) { host, args ->
        val jsEnv = this.env
        val foreground = memScoped {
            val flag = alloc<BooleanVar>()
            checkStatus(napi_get_value_bool(jsEnv, args[0], flag.ptr))
            flag.value
        }
        host.setForeground(foreground)
        null
    }
}

private val viewportCallback = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    applicationCallback(env, info, 3) { host, args ->
        val id = readInt(checkNotNull(args[0]))
        require(id >= 0) { "Expected a nonnegative window ID" }
        host.surface.setWindowViewport(id, IntOffset(readInt(checkNotNull(args[1])), readInt(checkNotNull(args[2]))))
        null
    }
}

private val backCallback = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    applicationCallback(env, info, 0) { host, _ -> value { napi_get_boolean(this.env, host.surface.dispatchBack(), it) } }
}

private val windowOrientationCallback = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    applicationCallback(env, info, 1) { host, args ->
        host.bindWindowOrientation(this.env, nullable(checkNotNull(args[0])))
        null
    }
}

private val windowHostCallback = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    applicationCallback(env, info, 1) { host, args ->
        host.bindWindowHost(this.env, nullable(checkNotNull(args[0])))
        null
    }
}

private val windowClosedCallback = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    applicationCallback(env, info, 1) { host, args ->
        host.closeWindow(readString(checkNotNull(args[0])))
        null
    }
}

private val childBackCallback = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    applicationCallback(env, info, 1) { host, args ->
        boolean(host.dispatchChildBack(readString(checkNotNull(args[0]))))
    }
}

private fun HarmonyNapi.nullable(argument: napi_value): napi_value? = memScoped {
    val nullValue = value { napi_get_null(env, it) }
    val result = alloc<BooleanVar>()
    checkStatus(napi_strict_equals(env, argument, nullValue, result.ptr))
    argument.takeUnless { result.value }
}

private val memoryCallback = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    applicationCallback(env, info, 0) { host, _ ->
        host.surface.notifyMemoryPressure()
        null
    }
}

private inline fun applicationCallback(
    env: napi_env?,
    info: napi_callback_info?,
    arity: Int,
    action: HarmonyNapi.(ComposeApplicationHost, CArrayPointer<napi_valueVar>) -> napi_value?,
): napi_value? = try {
    memScoped {
        val js = HarmonyNapi(checkNotNull(env))
        val count = alloc<ULongVar> { value = arity.toULong() }
        val args = allocArray<napi_valueVar>(arity.coerceAtLeast(1))
        val data = alloc<COpaquePointerVar>()
        js.checkStatus(napi_get_cb_info(env, info, count.ptr, args, null, data.ptr))
        require(count.value == arity.toULong()) { "Expected $arity arguments" }
        val host = checkNotNull(data.value).asStableRef<ComposeApplicationHost>().get()
        js.action(host, args)
    }
}
catch (failure: Throwable) {
    napi_throw_error(env, null, failure.message ?: "Compose application callback failed")
    null
}
