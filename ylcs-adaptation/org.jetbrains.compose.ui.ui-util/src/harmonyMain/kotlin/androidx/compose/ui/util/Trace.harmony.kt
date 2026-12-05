@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package androidx.compose.ui.util

import platform.harmony.ui.OH_HiTrace_CountTrace
import platform.harmony.ui.OH_HiTrace_FinishTrace
import platform.harmony.ui.OH_HiTrace_StartTrace

actual inline fun <T> trace(sectionName: String, block: () -> T): T {
    OH_HiTrace_StartTrace(sectionName)
    try { return block() }
    finally { OH_HiTrace_FinishTrace() }
}

actual fun traceValue(tag: String, value: Long) {
    OH_HiTrace_CountTrace(tag, value)
}
