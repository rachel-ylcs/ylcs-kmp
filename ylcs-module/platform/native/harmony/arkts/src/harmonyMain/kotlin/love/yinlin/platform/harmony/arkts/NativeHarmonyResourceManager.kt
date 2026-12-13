@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.arkts

import kotlinx.cinterop.*
import love.yinlin.platform.harmony.core.HarmonyResourceManager
import love.yinlin.platform.harmony.core.HarmonyResourceManager.ColorMode
import love.yinlin.platform.harmony.core.HarmonyResourceManager.RawFileException
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi
import platform.harmony.posix.SEEK_SET
import platform.harmony.resources.*

fun HarmonyNapi.openResourceManager(resources: ArkValue): HarmonyResourceManager? = withNativeValue(resources) { env, value ->
    OH_ResourceManager_InitNativeResourceManager(env.reinterpret(), value.reinterpret())?.let(::NativeHarmonyResourceManager)
}

private class NativeHarmonyResourceManager(private var handle: HarmonyResourceManagerHandle?) : HarmonyResourceManager {
    override fun hasRawFile(path: String): Boolean {
        val file = openRawFile(path) ?: return false
        OH_ResourceManager_CloseRawFile64(file)
        return true
    }

    override fun readRawFile(path: String, offset: Long, size: Long?): ByteArray {
        val file = openRawFile(path) ?: throw RawFileException()
        try {
            val length = OH_ResourceManager_GetRawFileSize64(file)
            if (length < 0) throw RawFileException("Unable to read the rawfile size")
            require(offset in 0 .. length) { "Resource offset is outside the rawfile: $path" }
            val requested = size ?: (length - offset)
            require(requested in 0 .. minOf(length - offset, Int.MAX_VALUE.toLong())) { "Invalid resource read size: $path" }
            if (requested == 0L) return ByteArray(0)
            if (offset != 0L && OH_ResourceManager_SeekRawFile64(file, offset, SEEK_SET) != 0) {
                throw RawFileException("Unable to seek the rawfile")
            }
            val bytes = ByteArray(requested.toInt())
            bytes.usePinned { pinned ->
                var count = 0
                while (count < bytes.size) {
                    val remaining = (bytes.size - count).toLong()
                    val read = OH_ResourceManager_ReadRawFile64(file, pinned.addressOf(count), remaining)
                    if (read !in 1 .. remaining) throw RawFileException("Unable to read the requested rawfile range")
                    count += read.toInt()
                }
            }
            return bytes
        }
        finally { OH_ResourceManager_CloseRawFile64(file) }
    }

    override fun colorMode(): ColorMode? = memScoped {
        val configuration = alloc<ResourceManager_Configuration>()
        val manager = checkNotNull(handle) { "The Harmony resource manager is closed" }
        if (OH_ResourceManager_GetResourceConfiguration(manager, configuration.ptr) != SUCCESS) return@memScoped null
        try {
            when (configuration.colorMode) {
                COLOR_MODE_DARK -> ColorMode.Dark
                COLOR_MODE_LIGHT -> ColorMode.Light
                else -> ColorMode.Unknown
            }
        }
        finally { OH_ResourceManager_ReleaseConfiguration(configuration.ptr) }
    }

    override fun close() {
        val manager = handle ?: return
        handle = null
        OH_ResourceManager_ReleaseNativeResourceManager(manager)
    }

    private fun openRawFile(path: String): HarmonyRawFileHandle? {
        require(path.none { it == '\u0000' || it == '\\' } && path.split('/').none { it.isEmpty() || it == "." || it == ".." }) {
            "Expected a relative HAP resource path"
        }
        val manager = checkNotNull(handle) { "The Harmony resource manager is closed" }
        return OH_ResourceManager_OpenRawFile64(manager, path)
    }
}
