package love.yinlin.foundation.fs

import kotlinx.io.RawSink
import love.yinlin.foundation.PlatformContext
import love.yinlin.foundation.fs.File
import platform.Foundation.*
import platform.posix.chdir

actual object PlatformFileSystem {
    actual val PathSeparator: Char = '/'
    actual val LineSeparator: String = "\n"

    actual fun appPath(context: PlatformContext, appName: String): File {
        val workingDir = getCurrentDirectory()
        if (workingDir != null && NSFileManager.defaultManager.isWritableFileAtPath(workingDir.path)) return workingDir
        return File(NSHomeDirectory(), "Library", "Application Support", appName)
    }

    actual fun dataPath(context: PlatformContext, appName: String): File = File(appPath(context, appName), "data")

    actual fun cachePath(context: PlatformContext, appName: String): File {
        val paths = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true)
        return File((paths.firstOrNull() as? String) ?: "", appName, "temp")
    }

    actual fun getCurrentDirectory(): File? = NSFileManager.defaultManager.currentDirectoryPath.takeIf { it.isNotEmpty() }?.let(
        File::invoke)

    actual fun setCurrentDirectory(path: File): Boolean = chdir(path.path) == 0

    actual fun buildFile(uri: String): File = NativeFile.from(uri)
    actual fun buildFile(parent: File, vararg parts: String): File = NativeFile.from(parent, *parts)

    internal actual fun manageFileSink(sink: RawSink) { }
    internal actual suspend fun awaitFileSinkClosed(sink: RawSink, failure: Throwable?) { }
}
