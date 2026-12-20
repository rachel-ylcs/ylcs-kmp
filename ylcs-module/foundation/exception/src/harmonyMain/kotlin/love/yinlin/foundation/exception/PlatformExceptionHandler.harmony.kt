package love.yinlin.foundation.exception

import love.yinlin.serialization.ObjectEmpty
import love.yinlin.serialization.ObjectNull
import love.yinlin.serialization.StringNull
import love.yinlin.exception.catchingNull
import love.yinlin.exception.cleaning
import love.yinlin.serialization.parseJson
import love.yinlin.platform.harmony.core.HarmonyAppCrashWatcher
import love.yinlin.platform.harmony.core.HarmonyLog
import kotlin.experimental.ExperimentalNativeApi

@OptIn(ExperimentalNativeApi::class)
internal actual fun setupPlatformExceptionHandler(crashKey: String, handler: ExceptionHandler): AutoCloseable {
    val installed = { error: Throwable ->
        handler.handle(crashKey, error, error.stackTraceToString())
    }

    val previous = setUnhandledExceptionHook(installed)

    val system = try {
        HarmonyAppCrashWatcher.subscribe { event ->
            val report = catchingNull { event.parseJson.ObjectNull } ?: return@subscribe
            if (report["crash_type"].StringNull != "NativeCrash") return@subscribe
            val exception = report["exception"].ObjectEmpty
            val error = Throwable(exception["message"].StringNull ?: "HarmonyOS NativeCrash")
            val details = buildString {
                appendLine("HarmonyOS NativeCrash")
                appendLine("time(ms): ${report["time"].StringNull}")
                appendLine("uuid: ${report["uuid"].StringNull}")
                appendLine("version: ${report["bundle_version"].StringNull}")
                appendLine(report["summary"].StringNull?.takeIf { it.isNotBlank() })
                if (exception.isNotEmpty()) append(exception)
                else append(error.message)
            }
            handler.handle(crashKey, error, details)
        }
    }
    catch (error: Throwable) {
        HarmonyLog.error("AppCrash", error.stackTraceToString())
        null
    }

    return AutoCloseable {
        cleaning({
            system?.close()
        }) {
            if (getUnhandledExceptionHook() === installed) setUnhandledExceptionHook(previous)
        }
    }
}
