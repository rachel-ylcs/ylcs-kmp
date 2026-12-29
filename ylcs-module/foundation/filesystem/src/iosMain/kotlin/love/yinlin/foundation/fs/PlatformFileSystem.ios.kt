package love.yinlin.foundation.fs

import kotlinx.io.RawSink
import love.yinlin.foundation.PlatformContext
import love.yinlin.foundation.fs.File
import platform.Foundation.*
import platform.posix.chdir

actual object PlatformFileSystem {
    actual val PathSeparator: Char = '/'
    actual val LineSeparator: String = "\n"

    private fun searchPath(directory: NSSearchPathDirectory): File {
        val paths = NSSearchPathForDirectoriesInDomains(directory, NSUserDomainMask, true)
        return File((paths.firstOrNull() as? String) ?: "")
    }

    actual fun appPath(context: PlatformContext, appName: String): File = File(NSHomeDirectory())

    actual fun dataPath(context: PlatformContext, appName: String): File = searchPath(NSDocumentDirectory)

    actual fun cachePath(context: PlatformContext, appName: String): File = File(searchPath(NSCachesDirectory), "temp")

    actual fun getCurrentDirectory(): File? = NSFileManager.defaultManager.currentDirectoryPath.takeIf { it.isNotEmpty() }?.let(
        File::invoke)

    actual fun setCurrentDirectory(path: File): Boolean = chdir(path.path) == 0

    actual fun buildFile(uri: String): File = NativeFile.from(uri)
    actual fun buildFile(parent: File, vararg parts: String): File = NativeFile.from(parent, *parts)

    internal actual fun manageFileSink(sink: RawSink) { }
    internal actual suspend fun awaitFileSinkClosed(sink: RawSink, failure: Throwable?) { }
}
