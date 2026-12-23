@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.foundation.fs

import love.yinlin.foundation.PlatformContext
import kotlin.js.*

private fun webPlatformName(): String = js("(typeof navigator !== \"undefined\" && navigator.platform) || \"unknown\"")

actual object PlatformFileSystem {
    private val isWin32 by lazy { webPlatformName().startsWith("win", true) }
    actual val PathSeparator: Char = '/'
    actual val LineSeparator: String = if (isWin32) "\r\n" else "\n"
    actual fun appPath(context: PlatformContext, appName: String): File = File("$PathSeparator$appName")
    actual fun dataPath(context: PlatformContext, appName: String): File =
        File("$PathSeparator$appName${PathSeparator}data")
    actual fun cachePath(context: PlatformContext, appName: String): File =
        File("$PathSeparator$appName${PathSeparator}cache${PathSeparator}temp")
    actual fun getCurrentDirectory(): File? = null
    actual fun setCurrentDirectory(path: File): Boolean = false
}
