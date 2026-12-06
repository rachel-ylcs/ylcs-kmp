package org.jetbrains.compose.resources

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.harmony.napi.napi_env
import platform.harmony.napi.napi_value
import platform.harmony.posix.SEEK_SET
import platform.harmony.resources.HarmonyRawFileHandle
import platform.harmony.resources.HarmonyResourceManagerHandle
import platform.harmony.resources.OH_ResourceManager_CloseRawFile64
import platform.harmony.resources.OH_ResourceManager_GetRawFileSize64
import platform.harmony.resources.OH_ResourceManager_InitNativeResourceManager
import platform.harmony.resources.OH_ResourceManager_OpenRawFile64
import platform.harmony.resources.OH_ResourceManager_ReadRawFile64
import platform.harmony.resources.OH_ResourceManager_ReleaseNativeResourceManager
import platform.harmony.resources.OH_ResourceManager_SeekRawFile64

/** Installs the Ability's resource manager for the application's Compose resources. */
@InternalResourceApi
fun initializeHarmonyResources(env: napi_env, resourceManager: napi_value): Boolean = HarmonyResourceReader.initialize(env, resourceManager)

internal actual fun getPlatformResourceReader(): ResourceReader = HarmonyResourceReader

private object HarmonyResourceReader : ResourceReader {
    private val lock = SynchronizedObject()
    private var manager: HarmonyResourceManagerHandle? = null

    fun initialize(env: napi_env, resourceManager: napi_value): Boolean {
        val next = OH_ResourceManager_InitNativeResourceManager(env, resourceManager) ?: return false
        synchronized(lock) {
            manager?.let(::OH_ResourceManager_ReleaseNativeResourceManager)
            manager = next
        }
        return true
    }

    override suspend fun read(path: String): ByteArray = readRange(path, 0, null)

    override suspend fun readPart(path: String, offset: Long, size: Long): ByteArray = readRange(path, offset, size)

    override fun getUri(path: String): String = withRawFile(path) {
        val hex = "0123456789ABCDEF"
        buildString {
            append("resource://rawfile/")
            for (byte in path.encodeToByteArray()) {
                val value = byte.toInt() and 0xFF
                val character = value.toChar()
                if (character in 'a' .. 'z' || character in 'A' .. 'Z' || character in '0' .. '9' || character in "-._~/") {
                    append(character)
                }
                else {
                    append('%')
                    append(hex[value shr 4])
                    append(hex[value and 0x0F])
                }
            }
        }
    }

    private fun readRange(path: String, offset: Long, size: Long?): ByteArray = withRawFile(path) { file ->
        val length = OH_ResourceManager_GetRawFileSize64(file)
        if (length < 0) throw MissingResourceException(path, "Unable to read the rawfile size")
        require(offset in 0 .. length) { "Resource offset is outside the rawfile: $path" }
        val requested = size ?: (length - offset)
        require(requested in 0 .. minOf(length - offset, Int.MAX_VALUE.toLong())) { "Invalid resource read size: $path" }
        if (requested == 0L) return@withRawFile ByteArray(0)
        if (offset != 0L && OH_ResourceManager_SeekRawFile64(file, offset, SEEK_SET) != 0) {
            throw MissingResourceException(path, "Unable to seek the rawfile")
        }
        val bytes = ByteArray(requested.toInt())
        bytes.usePinned { pinned ->
            var count = 0
            while (count < bytes.size) {
                val remaining = (bytes.size - count).toLong()
                val read = OH_ResourceManager_ReadRawFile64(file, pinned.addressOf(count), remaining)
                if (read !in 1 .. remaining) throw MissingResourceException(path, "Unable to read the requested rawfile range")
                count += read.toInt()
            }
        }
        bytes
    }

    private fun <T> withRawFile(path: String, block: (HarmonyRawFileHandle) -> T): T = synchronized(lock) {
        require(path.none { it == '\u0000' || it == '\\' } && path.split('/').none { it.isEmpty() || it == "." || it == ".." }) {
            "Expected a relative HAP resource path"
        }
        val resourceManager = checkNotNull(manager) { "The Harmony resource manager has not been initialized" }
        val file = OH_ResourceManager_OpenRawFile64(resourceManager, path) ?: throw MissingResourceException(path)
        try {
            block(file)
        }
        finally {
            OH_ResourceManager_CloseRawFile64(file)
        }
    }
}
