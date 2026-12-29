@file:Suppress("UNUSED_PARAMETER")

package love.yinlin.foundation.vfs

import kotlinx.io.RawSink
import love.yinlin.foundation.PlatformContext
import love.yinlin.foundation.fs.File

/**
 * [VfsFile] 配套的虚拟文件系统平台实现。
 *
 * 以 VFS 作为默认文件系统的目标可以声明 `actual typealias PlatformFileSystem = VfsPlatformFileSystem`。
 */
object VfsPlatformFileSystem {
    val PathSeparator: Char = '/'
    val LineSeparator: String = "\n"

    val fileSystem: VirtualFileSystem = VirtualFileSystem()

    fun file(uri: String): File = fileSystem.file(uri)

    fun file(parent: File, vararg parts: String): File = fileSystem.file(parent, *parts)

    fun appPath(context: PlatformContext, appName: String): File = fileSystem.file(appDirectory(appName))

    fun dataPath(context: PlatformContext, appName: String): File = fileSystem.file(appPath(context, appName), "data")

    fun cachePath(context: PlatformContext, appName: String): File = fileSystem.file(appPath(context, appName), "cache", "temp")

    fun getCurrentDirectory(): File? = fileSystem.currentDirectoryFile()

    fun setCurrentDirectory(path: File): Boolean = fileSystem.setCurrentDirectory(path)

    fun buildFile(uri: String): File = file(uri)

    fun buildFile(parent: File, vararg parts: String): File = file(parent, *parts)

    // VFS 的写入流同步关闭，提交无需延迟或额外等待。
    internal fun manageFileSink(sink: RawSink) { }

    internal suspend fun awaitFileSinkClosed(sink: RawSink, failure: Throwable?) { }

    private fun appDirectory(appName: String): String = if (appName.isEmpty()) "/" else "/$appName"
}
