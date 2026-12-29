package love.yinlin.foundation.vfs

import kotlinx.io.RawSink
import love.yinlin.foundation.PlatformContext
import love.yinlin.foundation.fs.File

/**
 * [VfsFile] 配套的虚拟文件系统平台实现
 *
 */
@Suppress("RedundantSuspendModifier", "MayBeConstant", "RedundantNullableReturnType", "UNUSED_PARAMETER")
object VfsPlatformFileSystem {
    private val fileSystem: VirtualFileSystem = VirtualFileSystem()

    val PathSeparator: Char = '/'

    val LineSeparator: String = "\n"

    fun buildFile(uri: String): File = fileSystem.file(uri)

    fun buildFile(parent: File, vararg parts: String): File = fileSystem.file(parent, *parts)

    fun appPath(context: PlatformContext, appName: String): File = fileSystem.file(if (appName.isEmpty()) "/" else "/$appName")

    fun dataPath(context: PlatformContext, appName: String): File = fileSystem.file(appPath(context, appName), "data")

    fun cachePath(context: PlatformContext, appName: String): File = fileSystem.file(appPath(context, appName), "cache", "temp")

    fun getCurrentDirectory(): File? = fileSystem.currentDirectoryFile()

    fun setCurrentDirectory(path: File): Boolean = fileSystem.setCurrentDirectory(path)

    internal fun manageFileSink(sink: RawSink) { }

    internal suspend fun awaitFileSinkClosed(sink: RawSink, failure: Throwable?) { }
}
