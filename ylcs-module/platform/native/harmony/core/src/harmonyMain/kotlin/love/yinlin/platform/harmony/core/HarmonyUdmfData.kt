@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyUdmfDataType
import kotlinx.cinterop.*
import platform.harmony.pasteboard.*

class HarmonyUdmfData internal constructor(private var handle: CPointer<HarmonyUdmfDataType>?) : AutoCloseable {
    fun addRecord(record: HarmonyUdmfRecord): Int = OH_UdmfData_AddRecord(requireHandle(), record.requireHandle())

    fun getRecordCount(): Int = OH_UdmfData_GetRecordCount(requireHandle())

    /** The record is owned by this data and becomes invalid when the data is destroyed. */
    fun getRecord(index: UInt): HarmonyUdmfRecord? =
        OH_UdmfData_GetRecord(requireHandle(), index)?.let { HarmonyUdmfRecord(it, this) }

    fun destroy() {
        val current = handle ?: return
        handle = null
        OH_UdmfData_Destroy(current)
    }

    override fun close() = destroy()

    internal fun requireHandle(): CPointer<HarmonyUdmfDataType> = checkNotNull(handle) { "The UDMF data is destroyed" }

    companion object {
        fun create(): HarmonyUdmfData? = OH_UdmfData_Create()?.let(::HarmonyUdmfData)
    }
}
