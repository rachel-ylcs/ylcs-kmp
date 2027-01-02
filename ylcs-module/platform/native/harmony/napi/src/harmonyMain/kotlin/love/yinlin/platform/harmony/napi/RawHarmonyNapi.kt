@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.napi

import platform.harmony.napi.*
import platform.harmony.napi.napi_valuetype.*
import kotlinx.cinterop.*

internal inline value class RawHarmonyNapi(val env: napi_env) {
    fun checkStatus(status: napi_status) {
        if (status == napi_ok) return
        val detail = if (status == napi_pending_exception) memScoped {
            val result = alloc<napi_valueVar>()
            if (napi_get_and_clear_last_exception(env, result.ptr) == napi_ok) {
                result.value?.let { exception ->
                    val message = alloc<napi_valueVar>()
                    if (napi_coerce_to_string(env, exception, message.ptr) == napi_ok) {
                        message.value?.let { runCatching { readString(it) }.getOrNull() }
                    }
                    else {
                        napi_get_and_clear_last_exception(env, result.ptr)
                        null
                    }
                }
            }
            else null
        }
        else null
        throw RuntimeException(detail ?: "OpenHarmony Node-API operation failed: $status")
    }

    inline fun value(action: (CPointer<napi_valueVar>) -> napi_status): napi_value = memScoped {
        val result = alloc<napi_valueVar>()
        checkStatus(action(result.ptr))
        checkNotNull(result.value)
    }

    fun <T> withHandleScope(block: RawHarmonyNapi.() -> T): T = memScoped {
        val result = alloc<napi_handle_scopeVar>()
        checkStatus(napi_open_handle_scope(env, result.ptr))
        val scope = checkNotNull(result.value)
        try { block() }
        finally { checkStatus(napi_close_handle_scope(env, scope)) }
    }

    fun retain(value: napi_value): napi_ref = memScoped {
        val reference = alloc<napi_refVar>()
        checkStatus(napi_create_reference(env, value, 1U, reference.ptr))
        checkNotNull(reference.value)
    }

    fun resolve(reference: napi_ref): napi_value = value { napi_get_reference_value(env, reference, it) }

    fun release(reference: napi_ref) = checkStatus(napi_delete_reference(env, reference))

    fun module(name: String): napi_value = value { napi_load_module(env, name, it) }

    fun property(owner: napi_value, name: String): napi_value = value { napi_get_named_property(env, owner, name, it) }

    fun has(owner: napi_value, name: String): Boolean = memScoped {
        val result = alloc<BooleanVar>()
        checkStatus(napi_has_named_property(env, owner, name, result.ptr))
        result.value
    }

    fun same(first: napi_value, second: napi_value): Boolean = memScoped {
        val result = alloc<BooleanVar>()
        checkStatus(napi_strict_equals(env, first, second, result.ptr))
        result.value
    }

    private fun type(value: napi_value): napi_valuetype = memScoped {
        val result = alloc<napi_valuetype.Var>()
        checkStatus(napi_typeof(env, value, result.ptr))
        result.value
    }

    fun isNullish(value: napi_value): Boolean = when (type(value)) {
        napi_null, napi_undefined -> true
        else -> false
    }

    fun isFunction(value: napi_value): Boolean = type(value) == napi_function

    fun unwrapNativeObject(value: napi_value): COpaquePointer = memScoped {
        val result = alloc<COpaquePointerVar>()
        checkStatus(napi_unwrap(env, value, result.ptr))
        checkNotNull(result.value)
    }

    fun put(owner: napi_value, name: String, value: napi_value) = checkStatus(napi_set_named_property(env, owner, name, value))

    fun string(text: String): napi_value = value { napi_create_string_utf8(env, text, text.encodeToByteArray().size.toULong(), it) }

    fun number(number: Int): napi_value = value { napi_create_int32(env, number, it) }

    fun number(number: Double): napi_value = value { napi_create_double(env, number, it) }

    fun boolean(flag: Boolean): napi_value = value { napi_get_boolean(env, flag, it) }

    fun objectValue(): napi_value = value { napi_create_object(env, it) }

    fun array(values: List<napi_value>): napi_value {
        val array = value { napi_create_array_with_length(env, values.size.toULong(), it) }
        values.forEachIndexed { index, item -> checkStatus(napi_set_element(env, array, index.toUInt(), item)) }
        return array
    }

    fun strings(values: List<String>): napi_value {
        val array = value { napi_create_array_with_length(env, values.size.toULong(), it) }
        values.forEachIndexed { index, text -> checkStatus(napi_set_element(env, array, index.toUInt(), string(text))) }
        return array
    }

    fun readInt(value: napi_value): Int = memScoped {
        val result = alloc<IntVar>()
        checkStatus(napi_get_value_int32(env, value, result.ptr))
        result.value
    }

    fun readBoolean(value: napi_value): Boolean = memScoped {
        val result = alloc<BooleanVar>()
        checkStatus(napi_get_value_bool(env, value, result.ptr))
        result.value
    }

    fun readDouble(value: napi_value): Double = memScoped {
        val result = alloc<DoubleVar>()
        checkStatus(napi_get_value_double(env, value, result.ptr))
        result.value
    }

    fun readString(value: napi_value): String = memScoped {
        val size = alloc<ULongVar>()
        checkStatus(napi_get_value_string_utf8(env, value, null, 0UL, size.ptr))
        val bytes = allocArray<ByteVar>(size.value.toLong() + 1L)
        checkStatus(napi_get_value_string_utf8(env, value, bytes, size.value + 1UL, size.ptr))
        bytes.readBytes(size.value.toInt()).decodeToString()
    }

    fun readStrings(array: napi_value): List<String> = memScoped {
        val length = alloc<UIntVar>()
        checkStatus(napi_get_array_length(env, array, length.ptr))
        List(length.value.toInt()) { index ->
            val text = value { napi_get_element(env, array, index.toUInt(), it) }
            readString(text)
        }
    }

    fun construct(constructor: napi_value, vararg arguments: napi_value): napi_value = memScoped {
        val args = cArguments(arguments)
        value { napi_new_instance(env, constructor, arguments.size.toULong(), args, it) }
    }

    fun call(owner: napi_value, name: String, vararg arguments: napi_value): napi_value = memScoped {
        val method = property(owner, name)
        val args = cArguments(arguments)
        value { napi_call_function(env, owner, method, arguments.size.toULong(), args, it) }
    }

    private fun MemScope.cArguments(arguments: Array<out napi_value>): CPointer<napi_valueVar>? = if (arguments.isEmpty()) null else allocArray<napi_valueVar>(arguments.size).apply {
        arguments.forEachIndexed { index, argument -> this[index] = argument }
    }
}
