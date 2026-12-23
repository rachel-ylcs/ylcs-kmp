package love.yinlin.foundation.fs

import kotlinx.io.IOException
import love.yinlin.foundation.PlatformContext
import love.yinlin.foundation.fs.File
import love.yinlin.platform.harmony.core.HarmonyDirectories

actual object PlatformFileSystem {
    actual val PathSeparator: Char = '/'
    actual val LineSeparator: String = "\n"

    actual fun appPath(context: PlatformContext, appName: String): File = dataPath(context, appName).parent ?: throw IOException("Cannot locate the OpenHarmony application sandbox")

    actual fun dataPath(context: PlatformContext, appName: String): File = File(HarmonyDirectories.applicationFiles())

    actual fun cachePath(context: PlatformContext, appName: String): File =
        File(File(HarmonyDirectories.applicationCache()), "temp")

    actual fun getCurrentDirectory(): File? = HarmonyDirectories.current()?.let { File(it) }

    actual fun setCurrentDirectory(path: File): Boolean = HarmonyDirectories.changeCurrent(path.path)
}