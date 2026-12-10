@file:OptIn(ExperimentalForeignApi::class)

package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import kotlinx.io.IOException
import love.yinlin.extension.cleaning
import platform.harmony.ability.*
import platform.harmony.posix.*

object HarmonyDirectories {
    fun applicationFiles(): String = applicationDirectory("files", ::OH_AbilityRuntime_ApplicationContextGetFilesDir)

    fun applicationCache(): String = applicationDirectory("cache", ::OH_AbilityRuntime_ApplicationContextGetCacheDir)

    fun current(): String? {
        val buffer = getcwd(null, 0UL) ?: return null
        return cleaning({ buffer.toKString() }) { free(buffer) }
    }

    fun changeCurrent(path: String): Boolean = chdir(path) == 0

    private fun applicationDirectory(name: String, read: (CValuesRef<ByteVar>?, Int, CValuesRef<IntVar>?) -> AbilityRuntime_ErrorCode): String = memScoped {
        val capacity = 4096
        val buffer = allocArray<ByteVar>(capacity)
        val length = alloc<IntVar> { value = 0 }
        val result = read(buffer, capacity, length.ptr)
        if (result != ABILITY_RUNTIME_ERROR_CODE_NO_ERROR) throw IOException("Cannot obtain the OpenHarmony application $name directory: $result")
        val size = length.value
        if (size !in 1 .. capacity) throw IOException("OpenHarmony returned an invalid application $name directory length: $size")
        val path = buffer.readBytes(size).decodeToString().trimEnd('\u0000', '/')
        if (!path.startsWith('/')) throw IOException("OpenHarmony returned an invalid application $name directory")
        path
    }
}
