package love.yinlin.foundation

import kotlinx.cinterop.*
import kotlinx.io.IOException
import platform.harmony.ability.ABILITY_RUNTIME_ERROR_CODE_NO_ERROR
import platform.harmony.ability.AbilityRuntime_ErrorCode
import platform.harmony.ability.OH_AbilityRuntime_ApplicationContextGetCacheDir
import platform.harmony.ability.OH_AbilityRuntime_ApplicationContextGetFilesDir

/** 通过 AbilityKit 访问本应用的进程级上下文。 */
@OptIn(ExperimentalForeignApi::class)
actual class PlatformContext private constructor() {
    companion object {
        val Instance = PlatformContext()
    }

    val filesDir: String get() = directory("files", ::OH_AbilityRuntime_ApplicationContextGetFilesDir)
    val cacheDir: String get() = directory("cache", ::OH_AbilityRuntime_ApplicationContextGetCacheDir)

    private fun directory(
        name: String,
        read: (CValuesRef<ByteVar>?, Int, CValuesRef<IntVar>?) -> AbilityRuntime_ErrorCode,
    ): String = memScoped {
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
