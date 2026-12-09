package love.yinlin.fs

import kotlinx.cinterop.*
import kotlinx.io.IOException
import love.yinlin.extension.cleaning
import love.yinlin.foundation.PlatformContext
import platform.harmony.ability.*
import platform.harmony.posix.*

@OptIn(ExperimentalForeignApi::class)
actual object PlatformFileSystem {
    actual val PathSeparator: Char = '/'
    actual val LineSeparator: String = "\n"

    actual fun appPath(context: PlatformContext, appName: String): File = dataPath(context, appName).parent ?: throw IOException("Cannot locate the OpenHarmony application sandbox")

    actual fun dataPath(context: PlatformContext, appName: String): File = applicationDirectory("files", ::OH_AbilityRuntime_ApplicationContextGetFilesDir)

    actual fun cachePath(context: PlatformContext, appName: String): File = File(applicationDirectory("cache", ::OH_AbilityRuntime_ApplicationContextGetCacheDir), "temp")

    actual fun getCurrentDirectory(): File? {
        val buffer = getcwd(null, 0UL) ?: return null
        return cleaning({
            File(buffer.toKString())
        }) {
            free(buffer)
        }
    }

    actual fun setCurrentDirectory(path: File): Boolean = chdir(path.path) == 0

    private fun applicationDirectory(
        name: String,
        read: (CValuesRef<ByteVar>?, Int, CValuesRef<IntVar>?) -> AbilityRuntime_ErrorCode,
    ): File = memScoped {
        val capacity = 4096
        val buffer = allocArray<ByteVar>(capacity)
        val length = alloc<IntVar> { value = 0 }
        val result = read(buffer, capacity, length.ptr)
        if (result != ABILITY_RUNTIME_ERROR_CODE_NO_ERROR) throw IOException("Cannot obtain the OpenHarmony application $name directory: $result")
        val size = length.value
        if (size !in 1 .. capacity) throw IOException("OpenHarmony returned an invalid application $name directory length: $size")
        val path = buffer.readBytes(size).decodeToString().trimEnd('\u0000', '/')
        if (!path.startsWith('/')) throw IOException("OpenHarmony returned an invalid application $name directory")
        File(path)
    }
}
