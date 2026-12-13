@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import cnames.structs.OH_UdmfRecord
import kotlinx.cinterop.*
import platform.harmony.pasteboard.*

class HarmonyUdmfRecord internal constructor(
    private var handle: CPointer<OH_UdmfRecord>?,
    private val owner: HarmonyUdmfData?,
) : AutoCloseable {
    fun addPlainText(text: HarmonyUdsPlainText): Int = OH_UdmfRecord_AddPlainText(requireHandle(), text.requireHandle())

    fun getPlainText(text: HarmonyUdsPlainText): Int = OH_UdmfRecord_GetPlainText(requireHandle(), text.requireHandle())

    fun destroy() {
        val current = handle ?: return
        handle = null
        if (owner == null) OH_UdmfRecord_Destroy(current)
    }

    override fun close() = destroy()

    internal fun requireHandle(): CPointer<OH_UdmfRecord> {
        owner?.requireHandle()
        return checkNotNull(handle) { "The UDMF record is destroyed" }
    }

    companion object {
        fun create(): HarmonyUdmfRecord? = OH_UdmfRecord_Create()?.let { HarmonyUdmfRecord(it, null) }
    }
}
