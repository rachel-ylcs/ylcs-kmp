package org.jetbrains.compose.resources

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import love.yinlin.platform.harmony.core.HarmonyResourceManager
import love.yinlin.platform.harmony.core.HarmonyResourceManager.RawFile64
import love.yinlin.platform.harmony.core.HarmonyResourceManager.SeekOrigin

/** Transfers ownership of [manager] to the Compose resource reader. Passing null releases the active manager. */
@InternalResourceApi
fun setHarmonyResourceManager(manager: HarmonyResourceManager?) = HarmonyResourceReader.replaceManager(manager)

internal actual fun getPlatformResourceReader(): ResourceReader = HarmonyResourceReader

private object HarmonyResourceReader : ResourceReader {
    private val lock = SynchronizedObject()
    private var manager: HarmonyResourceManager? = null

    fun replaceManager(next: HarmonyResourceManager?) {
        synchronized(lock) {
            if (manager !== next) {
                val previous = manager
                manager = next
                previous?.releaseNativeResourceManager()
            }
        }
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
        val length = getRawFileSize64(file)
        if (length < 0) throw MissingResourceException(path, "Unable to read the rawfile size")
        require(offset in 0 .. length) { "Resource offset is outside the rawfile: $path" }
        val requested = size ?: (length - offset)
        require(requested in 0 .. minOf(length - offset, Int.MAX_VALUE.toLong())) { "Invalid resource read size: $path" }
        if (offset != 0L && requested > 0L && seekRawFile64(file, offset, SeekOrigin.Start) != 0) {
            throw MissingResourceException(path, "Unable to seek the rawfile")
        }
        val bytes = ByteArray(requested.toInt())
        var count = 0
        while (count < bytes.size) {
            val remaining = bytes.size - count
            val read = readRawFile64(file, bytes, count, remaining)
            if (read !in 1L .. remaining.toLong()) throw MissingResourceException(path, "Unable to read the requested rawfile range")
            count += read.toInt()
        }
        bytes
    }

    private fun <T> withRawFile(path: String, block: HarmonyResourceManager.(RawFile64) -> T): T = synchronized(lock) {
        require(path.none { it == '\u0000' || it == '\\' } && path.split('/').none { it.isEmpty() || it == "." || it == ".." }) {
            "Expected a relative HAP resource path"
        }
        val resourceManager = checkNotNull(manager) { "The Harmony resource manager has not been initialized" }
        val file = resourceManager.openRawFile64(path) ?: throw MissingResourceException(path)
        try { resourceManager.block(file) }
        finally { resourceManager.closeRawFile64(file) }
    }
}
