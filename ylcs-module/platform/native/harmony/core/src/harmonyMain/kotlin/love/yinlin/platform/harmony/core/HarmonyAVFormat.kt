@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyAVFormatType
import kotlinx.cinterop.*
import platform.harmony.media.*

/** Format returned by the SDK. Callback formats are valid only during the callback. */
class HarmonyAVFormat internal constructor(
    private var handle: CPointer<HarmonyAVFormatType>?,
    private val owned: Boolean = true,
) : AutoCloseable {
    fun getInt(key: String): Int? = memScoped {
        val out = alloc<IntVar>()
        if (OH_AVFormat_GetIntValue(requireHandle(), key, out.ptr)) out.value else null
    }

    fun getUInt(key: String): UInt? = memScoped {
        val out = alloc<UIntVar>()
        if (OH_AVFormat_GetUintValue(requireHandle(), key, out.ptr)) out.value else null
    }

    fun getLong(key: String): Long? = memScoped {
        val out = alloc<LongVar>()
        if (OH_AVFormat_GetLongValue(requireHandle(), key, out.ptr)) out.value else null
    }

    fun getFloat(key: String): Float? = memScoped {
        val out = alloc<FloatVar>()
        if (OH_AVFormat_GetFloatValue(requireHandle(), key, out.ptr)) out.value else null
    }

    fun getDouble(key: String): Double? = memScoped {
        val out = alloc<DoubleVar>()
        if (OH_AVFormat_GetDoubleValue(requireHandle(), key, out.ptr)) out.value else null
    }

    fun getString(key: String): String? = memScoped {
        val out = alloc<CPointerVar<ByteVar>>()
        if (OH_AVFormat_GetStringValue(requireHandle(), key, out.ptr)) out.value?.toKString() else null
    }

    fun getBuffer(key: String): ByteArray? = memScoped {
        val address = alloc<CPointerVar<UByteVar>>()
        val size = alloc<ULongVar>()
        if (!OH_AVFormat_GetBuffer(requireHandle(), key, address.ptr, size.ptr)) return@memScoped null
        check(size.value <= Int.MAX_VALUE.toULong())
        address.value?.readBytes(size.value.toInt())
    }

    fun copy(): HarmonyAVFormat? {
        val source = requireHandle()
        val target = OH_AVFormat_Create() ?: return null
        if (OH_AVFormat_Copy(target, source)) return HarmonyAVFormat(target)
        OH_AVFormat_Destroy(target)
        return null
    }

    override fun close() {
        val current = handle ?: return
        handle = null
        if (owned) OH_AVFormat_Destroy(current)
    }

    private fun requireHandle(): CPointer<HarmonyAVFormatType> = checkNotNull(handle) { "The AV format is closed" }
}
