@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.ui.LOG_APP
import platform.harmony.ui.LOG_DEBUG
import platform.harmony.ui.LOG_ERROR
import platform.harmony.ui.LOG_FATAL
import platform.harmony.ui.LOG_INFO
import platform.harmony.ui.LOG_WARN
import platform.harmony.ui.OH_LOG_IsLoggable
import platform.harmony.ui.OH_LOG_Print

object HarmonyLog {
    enum class Level { Debug, Info, Warn, Error, Fatal }

    enum class Visibility { Private, Public }

    fun isLoggable(level: Level, tag: String, domain: UInt = 0u): Boolean =
        OH_LOG_IsLoggable(domain, tag, level.native)

    /** Writes [message] as text using the selected HiLog privacy setting. */
    fun log(level: Level, tag: String, message: String, domain: UInt = 0u, visibility: Visibility = Visibility.Private) {
        val format = when (visibility) {
            Visibility.Private -> "%{private}s"
            Visibility.Public -> "%{public}s"
        }
        OH_LOG_Print(LOG_APP, level.native, domain, tag, format, message)
    }

    private val Level.native get() = when (this) {
        Level.Debug -> LOG_DEBUG
        Level.Info -> LOG_INFO
        Level.Warn -> LOG_WARN
        Level.Error -> LOG_ERROR
        Level.Fatal -> LOG_FATAL
    }
}
