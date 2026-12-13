@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.ui.*

object HarmonyLog {
    enum class Level {
        Debug, Info, Warn, Error, Fatal;

        internal val native: LogLevel get() = when (this) {
            Debug -> LOG_DEBUG
            Info -> LOG_INFO
            Warn -> LOG_WARN
            Error -> LOG_ERROR
            Fatal -> LOG_FATAL
        }
    }

    enum class Visibility { Private, Public }

    fun isLoggable(level: Level, tag: String, domain: UInt = 0U): Boolean = OH_LOG_IsLoggable(domain, tag, level.native)

    fun print(level: Level, tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public): Int {
        val format = when (visibility) {
            Visibility.Private -> "%{private}s"
            Visibility.Public -> "%{public}s"
        }
        return OH_LOG_Print(LOG_APP, level.native, domain, tag, format, message)
    }

    fun debug(tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public) = print(Level.Debug, tag, message, domain, visibility)

    fun info(tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public) = print(Level.Info, tag, message, domain, visibility)

    fun warn(tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public) = print(Level.Warn, tag, message, domain, visibility)

    fun error(tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public) = print(Level.Error, tag, message, domain, visibility)

    fun fatal(tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public) = print(Level.Fatal, tag, message, domain, visibility)
}
