@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.pasteboard.*

class HarmonyPasteboard private constructor(private var handle: HarmonyPasteboardHandle?) : AutoCloseable {
    data class DataResult(val status: Int, val data: HarmonyUdmfData?)

    fun hasType(type: String): Boolean {
        require('\u0000' !in type)
        return OH_Pasteboard_HasType(requireHandle(), type)
    }

    fun getData(): DataResult = memScoped {
        val status = alloc<IntVar> { value = 0 }
        val data = OH_Pasteboard_GetData(requireHandle(), status.ptr)
        DataResult(status.value, data?.let(::HarmonyUdmfData))
    }

    fun setData(data: HarmonyUdmfData): Int = OH_Pasteboard_SetData(requireHandle(), data.requireHandle())

    fun clearData(): Int = OH_Pasteboard_ClearData(requireHandle())

    fun destroy() {
        val current = handle ?: return
        handle = null
        OH_Pasteboard_Destroy(current)
    }

    override fun close() = destroy()

    private fun requireHandle(): HarmonyPasteboardHandle = checkNotNull(handle) { "The pasteboard is destroyed" }

    companion object {
        fun create(): HarmonyPasteboard? = OH_Pasteboard_Create()?.let(::HarmonyPasteboard)
    }
}
