@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyAVMediaSourceType
import kotlinx.cinterop.*
import platform.harmony.media.*

class HarmonyAVMediaSource private constructor(private var handle: CPointer<HarmonyAVMediaSourceType>?) : AutoCloseable {
    fun setMimeType(mimeType: String): Int {
        require('\u0000' !in mimeType)
        return OH_AVMediaSource_SetMimeType(requireHandle(), mimeType).toInt()
    }

    fun destroy(): Int {
        val current = handle ?: return HarmonyAVPlayer.Success
        val result = OH_AVMediaSource_Destroy(current).toInt()
        if (result == HarmonyAVPlayer.Success) handle = null
        return result
    }

    override fun close() { check(destroy() == HarmonyAVPlayer.Success) { "Could not destroy the media source" } }

    internal fun requireHandle(): CPointer<HarmonyAVMediaSourceType> = checkNotNull(handle) { "The media source is destroyed" }

    companion object {
        fun createWithUrl(url: String): HarmonyAVMediaSource? {
            require('\u0000' !in url)
            return OH_AVMediaSource_CreateWithUrl(url, null)?.let(::HarmonyAVMediaSource)
        }

        fun createWithFd(fd: Int, offset: Long, size: Long): HarmonyAVMediaSource? =
            OH_AVMediaSource_CreateWithFd(fd, offset, size)?.let(::HarmonyAVMediaSource)
    }
}
