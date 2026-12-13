package androidx.compose.ui.util

import love.yinlin.platform.harmony.core.HarmonyHiTrace

actual inline fun <T> trace(sectionName: String, block: () -> T): T {
    HarmonyHiTrace.startTrace(sectionName)
    try { return block() }
    finally { HarmonyHiTrace.finishTrace() }
}

actual fun traceValue(tag: String, value: Long) = HarmonyHiTrace.countTrace(tag, value)
