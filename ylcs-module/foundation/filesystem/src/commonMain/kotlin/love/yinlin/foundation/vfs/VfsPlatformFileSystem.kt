@file:Suppress("UNUSED_PARAMETER")

package love.yinlin.foundation.vfs

import love.yinlin.foundation.PlatformContext
import love.yinlin.foundation.fs.File

/**
 * [VfsFile] 配套的虚拟文件系统平台实现。
 *
 * 新目标平台的 `PlatformFileSystem` 可以委托给此对象，例如由 `buildFile` 调用 [file]。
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

    private fun appDirectory(appName: String): String = if (appName.isEmpty()) "/" else "/$appName"
}
