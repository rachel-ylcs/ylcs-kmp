@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import cnames.structs.InputMethod_PrivateCommand
import kotlinx.cinterop.*
import platform.harmony.inputmethod.*

class HarmonyPrivateCommand private constructor(internal val handle: CPointer<InputMethod_PrivateCommand>) : AutoCloseable {
    enum class CommandValueType { None, Text, Bool, Int32 }

    fun setKey(key: String): InputMethod_ErrorCode = memScoped {
        val bytes = allocArray<ByteVar>(maxOf(key.encodeToByteArray().size, 1))
        key.encodeToByteArray().forEachIndexed { index, byte -> bytes[index] = byte }
        OH_PrivateCommand_SetKey(handle, bytes, key.encodeToByteArray().size.toULong())
    }

    fun setBoolValue(value: Boolean): InputMethod_ErrorCode = OH_PrivateCommand_SetBoolValue(handle, value)

    fun setIntValue(value: Int): InputMethod_ErrorCode = OH_PrivateCommand_SetIntValue(handle, value)

    fun setStrValue(value: String): InputMethod_ErrorCode = memScoped {
        val encoded = value.encodeToByteArray()
        val bytes = allocArray<ByteVar>(maxOf(encoded.size, 1))
        encoded.forEachIndexed { index, byte -> bytes[index] = byte }
        OH_PrivateCommand_SetStrValue(handle, bytes, encoded.size.toULong())
    }

    fun getKey(): String? = readBytes(::OH_PrivateCommand_GetKey)

    fun getValueType(): CommandValueType? = memScoped {
        val type = alloc<UIntVar>()
        if (OH_PrivateCommand_GetValueType(handle, type.ptr) != IME_ERR_OK) null else CommandValueType.entries.getOrNull(type.value.toInt())
    }

    fun getBoolValue(): Boolean? = memScoped {
        val value = alloc<BooleanVar>()
        if (OH_PrivateCommand_GetBoolValue(handle, value.ptr) != IME_ERR_OK) null else value.value
    }

    fun getIntValue(): Int? = memScoped {
        val value = alloc<IntVar>()
        if (OH_PrivateCommand_GetIntValue(handle, value.ptr) != IME_ERR_OK) null else value.value
    }

    fun getStrValue(): String? = readBytes(::OH_PrivateCommand_GetStrValue)

    override fun close() = OH_PrivateCommand_Destroy(handle)

    private fun readBytes(read: (CValuesRef<InputMethod_PrivateCommand>?, CValuesRef<CPointerVar<ByteVar>>?, CValuesRef<ULongVar>?) -> InputMethod_ErrorCode): String? = memScoped {
        val pointer = alloc<CPointerVar<ByteVar>>()
        val length = alloc<ULongVar> { value = 0uL }
        if (read(handle, pointer.ptr, length.ptr) != IME_ERR_OK) return@memScoped null
        val bytes = pointer.value ?: return@memScoped null
        bytes.readBytes(length.value.toInt()).decodeToString()
    }

    companion object {
        fun create(key: String): HarmonyPrivateCommand? = memScoped {
            val encoded = key.encodeToByteArray()
            val bytes = allocArray<ByteVar>(maxOf(encoded.size, 1))
            encoded.forEachIndexed { index, byte -> bytes[index] = byte }
            OH_PrivateCommand_Create(bytes, encoded.size.toULong())?.let(::HarmonyPrivateCommand)
        }
    }
}
