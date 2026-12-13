@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyAVBufferType
import kotlinx.cinterop.*
import platform.harmony.media.*
import platform.harmony.posix.memcpy

/** A buffer borrowed from AVPlayer. Access is valid only during the callback. */
class HarmonyAVBuffer internal constructor(private var handle: CPointer<HarmonyAVBufferType>?, private val writable: Boolean) {
    data class Attributes(val presentationTimeUs: Long, val size: Int, val offset: Int, val flags: UInt)

    val capacity: Int get() = OH_AVBuffer_GetCapacity(requireHandle())

    fun getAttributes(): Attributes? = memScoped {
        val output = alloc<OH_AVCodecBufferAttr>()
        if (OH_AVBuffer_GetBufferAttr(requireHandle(), output.ptr).toInt() != HarmonyAVPlayer.Success) return@memScoped null
        Attributes(output.pts, output.size, output.offset, output.flags)
    }

    fun setAttributes(attributes: Attributes): Int = memScoped {
        check(writable) { "The buffer is read-only" }
        checkRange(attributes.offset, attributes.size)
        val input = alloc<OH_AVCodecBufferAttr> {
            pts = attributes.presentationTimeUs
            size = attributes.size
            offset = attributes.offset
            flags = attributes.flags
        }
        OH_AVBuffer_SetBufferAttr(requireHandle(), input.ptr).toInt()
    }

    fun read(offset: Int, size: Int): ByteArray {
        checkRange(offset, size)
        if (size == 0) return []
        val address = checkNotNull(OH_AVBuffer_GetAddr(requireHandle()))
        return checkNotNull(address + offset).readBytes(size)
    }

    fun write(bytes: ByteArray, offset: Int = 0, size: Int = bytes.size) {
        check(writable) { "The buffer is read-only" }
        require(size in 0 .. bytes.size)
        checkRange(offset, size)
        if (size == 0) return
        val address = checkNotNull(OH_AVBuffer_GetAddr(requireHandle()))
        val destination = checkNotNull(address + offset)
        bytes.usePinned { memcpy(destination, it.addressOf(0), size.toULong()) }
    }

    internal fun invalidate() { handle = null }

    private fun requireHandle(): CPointer<HarmonyAVBufferType> = checkNotNull(handle) { "The AV buffer is no longer valid" }

    private fun checkRange(offset: Int, size: Int) {
        require(offset >= 0 && size >= 0 && offset.toLong() + size <= capacity.toLong())
    }
}
