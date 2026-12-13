@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.harmony.ui.HiTraceId

data class HarmonyHiTraceId(
    val chainId: ULong,
    val spanId: ULong,
    val parentSpanId: ULong,
    val flags: Int,
    val valid: Boolean,
    val version: UInt = 0U,
) {
    internal fun <T> useNative(block: (CPointer<HiTraceId>) -> T): T = memScoped {
        val id = alloc<HiTraceId>()
        id.valid = if (valid) 1UL else 0UL
        id.ver = version.toULong()
        id.chainId = chainId
        id.flags = flags.toULong()
        id.spanId = spanId
        id.parentSpanId = parentSpanId
        block(id.ptr)
    }
}
