package love.yinlin.foundation.fs

import android.system.Os
import love.yinlin.exception.catchingNull
import love.yinlin.foundation.PlatformContext
import love.yinlin.foundation.fs.File

actual object PlatformFileSystem {
    actual val PathSeparator: Char = java.io.File.separatorChar
    actual val LineSeparator: String = System.lineSeparator()
    actual fun appPath(context: PlatformContext, appName: String): File = File(context.dataDir.absolutePath)
    actual fun dataPath(context: PlatformContext, appName: String): File = File(context.filesDir.absolutePath)
    actual fun cachePath(context: PlatformContext, appName: String): File = File(context.cacheDir.absolutePath, "temp")
    actual fun getCurrentDirectory(): File? = catchingNull { File(Os.readlink("/proc/self/cwd")) }
    actual fun setCurrentDirectory(path: File): Boolean = false
}
