@file:OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import love.yinlin.platform.harmony.interop.rachel_harmony_hilog_vprint
import platform.harmony.ui.*
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.native.concurrent.ThreadLocal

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

    enum class Visibility(internal val format: String) {
        Private("%{private}s"),
        Public("%{public}s"),
    }

    enum class Prefer {
        Unset, Close, Open;

        internal val native: PreferStrategy get() = when (this) {
            Unset -> UNSET_LOGLEVEL
            Close -> PREFER_CLOSE_LOG
            Open -> PREFER_OPEN_LOG
        }
    }

    fun isLoggable(level: Level, tag: String, domain: UInt = 0U): Boolean = OH_LOG_IsLoggable(domain, tag, level.native)

    fun print(level: Level, tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public): Int =
        OH_LOG_Print(LOG_APP, level.native, domain, tag, visibility.format, message)

    fun vPrint(level: Level, tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public): Int =
        rachel_harmony_hilog_vprint(level.native, domain, tag, visibility.format, message)

    fun printMsg(level: Level, tag: String, message: String, domain: UInt = 0U): Int = OH_LOG_PrintMsg(LOG_APP, level.native, domain, tag, message)

    fun printMsgByLen(level: Level, tag: String, message: String, domain: UInt = 0U): Int {
        val tagLength = tag.encodeToByteArray().size.toULong()
        val messageLength = message.encodeToByteArray().size.toULong()
        return OH_LOG_PrintMsgByLen(LOG_APP, level.native, domain, tag, tagLength, message, messageLength)
    }

    /** Process-wide registration. Serialize registration calls. The handler may run on any logging thread. */
    fun setCallback(callback: ((Level, UInt, String, String) -> Unit)?) {
        owner.store(callback)
        OH_LOG_SetCallback(if (callback == null) null else logCallback)
    }

    fun setMinLevel(level: Level) = OH_LOG_SetMinLogLevel(level.native)

    fun setLevel(level: Level, prefer: Prefer) = OH_LOG_SetLogLevel(level.native, prefer.native)

    fun debug(tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public) = print(Level.Debug, tag, message, domain, visibility)

    fun info(tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public) = print(Level.Info, tag, message, domain, visibility)

    fun warn(tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public) = print(Level.Warn, tag, message, domain, visibility)

    fun error(tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public) = print(Level.Error, tag, message, domain, visibility)

    fun fatal(tag: String, message: String, domain: UInt = 0U, visibility: Visibility = Visibility.Public) = print(Level.Fatal, tag, message, domain, visibility)

    private val owner = AtomicReference<((Level, UInt, String, String) -> Unit)?>(null)

    private val logCallback = staticCFunction { _: UInt, level: UInt, domain: UInt, tag: CPointer<ByteVar>?, message: CPointer<ByteVar>? ->
        if (dispatchingLog) return@staticCFunction
        val receiver = owner.load() ?: return@staticCFunction
        val resolved = Level.entries.firstOrNull { it.native == level } ?: return@staticCFunction
        dispatchingLog = true
        try { receiver(resolved, domain, tag?.toKString() ?: "", message?.toKString() ?: "") }
        catch (_: Throwable) {}
        finally { dispatchingLog = false }
    }
}

@ThreadLocal
private var dispatchingLog = false
