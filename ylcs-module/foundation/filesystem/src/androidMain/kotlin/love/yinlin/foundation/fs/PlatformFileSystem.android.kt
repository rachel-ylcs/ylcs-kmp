package love.yinlin.foundation.fs

import android.system.Os
import love.yinlin.exception.catchingNull
import kotlinx.io.RawSink
import love.yinlin.foundation.PlatformContext

actual object PlatformFileSystem {
    actual val PathSeparator: Char = java.io.File.separatorChar
    actual val LineSeparator: String = System.lineSeparator()
    internal actual fun buildFile(uri: String): File = JvmFile.from(uri)
    internal actual fun buildFile(parent: File, vararg parts: String): File = JvmFile.from(parent, *parts)
    actual fun appPath(context: PlatformContext, appName: String): File = File(context.dataDir.absolutePath)
    actual fun dataPath(context: PlatformContext, appName: String): File = File(context.filesDir.absolutePath)
    actual fun cachePath(context: PlatformContext, appName: String): File = File(context.cacheDir.absolutePath, "temp")
    actual fun getCurrentDirectory(): File? = catchingNull { File(Os.readlink("/proc/self/cwd")) }
    actual fun setCurrentDirectory(path: File): Boolean = false

    internal actual fun manageFileSink(sink: RawSink) { }
    internal actual suspend fun awaitFileSinkClosed(sink: RawSink, failure: Throwable?) { }
}
