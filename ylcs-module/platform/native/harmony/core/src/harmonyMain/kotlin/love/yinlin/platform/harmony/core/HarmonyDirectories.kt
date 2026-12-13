@file:OptIn(ExperimentalForeignApi::class)

package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.ability.*
import platform.harmony.posix.*

object HarmonyDirectories {
    fun applicationFiles(): String = applicationDirectory("files", ::OH_AbilityRuntime_ApplicationContextGetFilesDir)

    fun applicationCache(): String = applicationDirectory("cache", ::OH_AbilityRuntime_ApplicationContextGetCacheDir)

    fun applicationBundleCode(): String = applicationDirectory("bundle code", ::OH_AbilityRuntime_ApplicationContextGetBundleCodeDir)

    fun applicationDatabase(): String = applicationDirectory("database", ::OH_AbilityRuntime_ApplicationContextGetDatabaseDir)

    fun applicationDistributedFiles(): String = applicationDirectory("distributed files", ::OH_AbilityRuntime_ApplicationContextGetDistributedFilesDir)

    fun applicationCloudFile(): String = applicationDirectory("cloud file", ::OH_AbilityRuntime_ApplicationContextGetCloudFileDir)

    fun applicationLogFile(): String = applicationDirectory("log file", ::OH_AbilityRuntime_ApplicationContextGetLogFileDir)

    fun applicationPreferences(): String = applicationDirectory("preferences", ::OH_AbilityRuntime_ApplicationContextGetPreferencesDir)

    fun applicationResource(moduleName: String): String = readDirectory("resource", { buffer, size, length -> OH_AbilityRuntime_ApplicationContextGetResourceDir(moduleName, buffer, size, length) })
        ?: throw RuntimeException("The OpenHarmony application context does not exist, so it has no resource directory")

    fun temporary(): String? = readDirectory("temporary", ::OH_AbilityRuntime_ApplicationContextGetTempDir)

    fun current(): String? {
        val buffer = getcwd(null, 0UL) ?: return null
        return try { buffer.toKString() }
        finally { free(buffer) }
    }

    fun changeCurrent(path: String): Boolean = chdir(path) == 0

    internal fun readContextText(label: String, read: (CValuesRef<ByteVar>?, Int, CValuesRef<IntVar>?) -> AbilityRuntime_ErrorCode): String? = memScoped {
        val capacity = 4096
        val buffer = allocArray<ByteVar>(capacity)
        val length = alloc<IntVar> { value = 0 }
        val result = read(buffer, capacity, length.ptr)
        if (result == ABILITY_RUNTIME_ERROR_CODE_CONTEXT_NOT_EXIST) return@memScoped null
        if (result != ABILITY_RUNTIME_ERROR_CODE_NO_ERROR) throw RuntimeException("Cannot obtain the OpenHarmony application $label: $result")
        val size = length.value
        if (size !in 1 .. capacity) throw RuntimeException("OpenHarmony returned an invalid application $label length: $size")
        buffer.readBytes(size).decodeToString().trimEnd('\u0000')
    }

    private fun applicationDirectory(name: String, read: (CValuesRef<ByteVar>?, Int, CValuesRef<IntVar>?) -> AbilityRuntime_ErrorCode): String =
        readDirectory(name, read) ?: throw RuntimeException("The OpenHarmony application context does not exist, so it has no $name directory")

    private fun readDirectory(name: String, read: (CValuesRef<ByteVar>?, Int, CValuesRef<IntVar>?) -> AbilityRuntime_ErrorCode): String? {
        val path = readContextText("$name directory", read)?.trimEnd('/') ?: return null
        if (!path.startsWith('/')) throw RuntimeException("OpenHarmony returned an invalid application $name directory")
        return path
    }
}
