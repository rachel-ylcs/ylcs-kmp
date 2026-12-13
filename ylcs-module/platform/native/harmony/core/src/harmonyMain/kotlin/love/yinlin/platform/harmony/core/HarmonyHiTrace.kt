package love.yinlin.platform.harmony.core

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.ui.OH_HiTrace_CountTrace
import platform.harmony.ui.OH_HiTrace_FinishTrace
import platform.harmony.ui.OH_HiTrace_StartTrace

@OptIn(ExperimentalForeignApi::class)
object HarmonyHiTrace {
    fun startTrace(name: String) = OH_HiTrace_StartTrace(name)

    fun finishTrace() = OH_HiTrace_FinishTrace()

    fun countTrace(name: String, count: Long) = OH_HiTrace_CountTrace(name, count)
}
