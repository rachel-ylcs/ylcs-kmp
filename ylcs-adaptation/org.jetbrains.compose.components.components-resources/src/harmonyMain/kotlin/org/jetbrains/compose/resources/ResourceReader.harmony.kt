package org.jetbrains.compose.resources

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import love.yinlin.platform.harmony.core.HarmonyResourceManager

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
                previous?.close()
            }
        }
    }

    override suspend fun read(path: String): ByteArray = readRange(path, 0, null)

    override suspend fun readPart(path: String, offset: Long, size: Long): ByteArray = readRange(path, offset, size)

    override fun getUri(path: String): String {
        if (!withManager { it.hasRawFile(path) }) throw MissingResourceException(path)
        val hex = "0123456789ABCDEF"
        return buildString {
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

    private fun readRange(path: String, offset: Long, size: Long?): ByteArray = try {
        withManager { it.readRawFile(path, offset, size) }
    }
    catch (failure: HarmonyResourceManager.RawFileException) {
        val detail = failure.message ?: throw MissingResourceException(path)
        throw MissingResourceException(path, detail)
    }

    private fun <T> withManager(block: (HarmonyResourceManager) -> T): T = synchronized(lock) { block(checkNotNull(manager) { "The Harmony resource manager has not been initialized" }) }
}
