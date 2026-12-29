package love.yinlin.foundation.fs

import kotlinx.io.RawSink
import love.yinlin.foundation.PlatformContext
import love.yinlin.foundation.fs.File
import love.yinlin.platform.Platform
import love.yinlin.platform.platform
import java.nio.file.Files
import java.nio.file.Paths

actual object PlatformFileSystem {
    actual val PathSeparator: Char = java.io.File.separatorChar
    actual val LineSeparator: String = System.lineSeparator()

    actual fun appPath(context: PlatformContext, appName: String): File {
        val workingDir = File(System.getProperty("user.dir"))
        val homeDir = File(System.getProperty("user.home"))
        return if (Files.isWritable(Paths.get(workingDir.toString()))) workingDir else when (platform) {
            Platform.Windows -> System.getenv("APPDATA")?.let { File(it, appName) } ?: workingDir
            Platform.Linux -> File(
                System.getenv("XDG_DATA_HOME")?.let(File::invoke) ?: File(
                    homeDir,
                    ".local",
                    "share"
                ), appName
            )
            Platform.MacOS -> File(homeDir, "Library", "Application Support", appName)
            else -> workingDir
        }
    }

    actual fun dataPath(context: PlatformContext, appName: String): File = File(appPath(context, appName), "data")

    actual fun cachePath(context: PlatformContext, appName: String): File =
        File(System.getProperty("java.io.tmpdir"), appName, "temp")

    actual fun getCurrentDirectory(): File? = System.getProperty("user.dir")?.takeIf { it.isNotEmpty() }?.let(File::invoke)

    actual fun setCurrentDirectory(path: File): Boolean = false

    actual fun buildFile(uri: String): File = JvmFile.from(uri)
    actual fun buildFile(parent: File, vararg parts: String): File = JvmFile.from(parent, *parts)

    internal actual fun manageFileSink(sink: RawSink) { }
    internal actual suspend fun awaitFileSinkClosed(sink: RawSink, failure: Throwable?) { }
}
