package love.yinlin.fs

import kotlinx.cinterop.*
import kotlinx.io.IOException
import love.yinlin.foundation.PlatformContext
import platform.harmony.posix.chdir
import platform.harmony.posix.free
import platform.harmony.posix.getcwd

@OptIn(ExperimentalForeignApi::class)
actual object PlatformFileSystem {
    actual val PathSeparator: Char = '/'
    actual val LineSeparator: String = "\n"

    actual fun appPath(context: PlatformContext, appName: String): File =
        dataPath(context, appName).parent ?: throw IOException("Cannot locate the OpenHarmony application sandbox")

    actual fun dataPath(context: PlatformContext, appName: String): File = File(context.filesDir)

    actual fun cachePath(context: PlatformContext, appName: String): File = File(context.cacheDir, "temp")

    actual fun getCurrentDirectory(): File? {
        val buffer = getcwd(null, 0UL) ?: return null
        try {
            return File(buffer.toKString())
        }
        finally {
            free(buffer)
        }
    }

    actual fun setCurrentDirectory(path: File): Boolean = chdir(path.path) == 0
}
