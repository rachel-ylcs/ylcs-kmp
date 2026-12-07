@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.foundation

import kotlinx.cinterop.*
import kotlinx.io.IOException
import platform.harmony.napi.*

@ExperimentalForeignApi
class HarmonyNapi(val env: napi_env) {
    fun checkStatus(status: napi_status) {
        if (status == napi_ok) return
        if (status == napi_pending_exception) memScoped {
            napi_get_and_clear_last_exception(env, alloc<napi_valueVar>().ptr)
        }
        throw IOException("OpenHarmony Node-API operation failed: $status")
    }

    inline fun value(action: (CPointer<napi_valueVar>) -> napi_status): napi_value = memScoped {
        val result = alloc<napi_valueVar>()
        checkStatus(action(result.ptr))
        checkNotNull(result.value)
    }

    fun module(name: String): napi_value = value { napi_load_module(env, name, it) }
    fun property(owner: napi_value, name: String): napi_value = value { napi_get_named_property(env, owner, name, it) }
    fun put(owner: napi_value, name: String, value: napi_value) = checkStatus(napi_set_named_property(env, owner, name, value))
    fun string(text: String): napi_value = value { napi_create_string_utf8(env, text, text.encodeToByteArray().size.toULong(), it) }
    fun number(number: Int): napi_value = value { napi_create_int32(env, number, it) }
    fun objectValue(): napi_value = value { napi_create_object(env, it) }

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

    fun readStrings(array: napi_value): List<String> = memScoped {
        val length = alloc<UIntVar>()
        checkStatus(napi_get_array_length(env, array, length.ptr))
        List(length.value.toInt()) { index ->
            val text = value { napi_get_element(env, array, index.toUInt(), it) }
            val size = alloc<ULongVar>()
            checkStatus(napi_get_value_string_utf8(env, text, null, 0UL, size.ptr))
            val bytes = allocArray<ByteVar>(size.value.toLong() + 1L)
            checkStatus(napi_get_value_string_utf8(env, text, bytes, size.value + 1UL, size.ptr))
            bytes.readBytes(size.value.toInt()).decodeToString()
        }
    }

    fun construct(constructor: napi_value, context: napi_value): napi_value = memScoped {
        val argument = alloc<napi_valueVar> { this.value = context }
        value { napi_new_instance(env, constructor, 1UL, argument.ptr, it) }
    }

    fun call(owner: napi_value, name: String, vararg arguments: napi_value): napi_value = memScoped {
        val method = property(owner, name)
        val args = if (arguments.isEmpty()) null else allocArray<napi_valueVar>(arguments.size).apply {
            arguments.forEachIndexed { index, argument -> this[index] = argument }
        }
        value { napi_call_function(env, owner, method, arguments.size.toULong(), args, it) }
    }
}
