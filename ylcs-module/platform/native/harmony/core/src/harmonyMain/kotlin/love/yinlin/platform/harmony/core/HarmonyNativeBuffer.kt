@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import love.yinlin.platform.harmony.interop.HarmonyIPCParcelType
import love.yinlin.platform.harmony.interop.rachel_harmony_delete_metadata
import love.yinlin.platform.harmony.interop.rachel_harmony_set_dma_buffer_name
import platform.harmony.graphics.*

@OptIn(ExperimentalForeignApi::class)
inline value class HarmonyNativeBuffer private constructor(internal val handle: HarmonyNativeBufferHandle) {
    data class Config(val width: Int, val height: Int, val format: Int, val usage: Int, val stride: Int) {
        val isRgba8888: Boolean get() = format == NATIVEBUFFER_PIXEL_FMT_RGBA_8888.toInt()
    }

    data class Plane(val offset: ULong, val rowStride: UInt, val columnStride: UInt)

    data class Planes(val address: Long, val planes: List<Plane>) {
        val count: Int get() = planes.size
    }

    data class Mapping(val address: Long, val config: Config)

    fun getConfig(): Config = memScoped {
        val config = alloc<OH_NativeBuffer_Config>()
        OH_NativeBuffer_GetConfig(handle, config.ptr)
        config.snapshot()
    }

    fun getSeqNum(): UInt = OH_NativeBuffer_GetSeqNum(handle)

    fun reference(): Int = OH_NativeBuffer_Reference(handle)

    fun unreference(): Int = OH_NativeBuffer_Unreference(handle)

    fun map(): Long? = memScoped {
        val pixels = alloc<COpaquePointerVar>()
        checkStatus("MapBuffer", OH_NativeBuffer_Map(handle, pixels.ptr))
        pixels.value?.rawValue?.toLong()
    }

    /** A successful mapping transfers closing [fence] to the SDK. */
    fun mapWaitFence(fence: Int): Long? = memScoped {
        val pixels = alloc<COpaquePointerVar>()
        checkStatus("MapWaitFence", OH_NativeBuffer_MapWaitFence(handle, fence, pixels.ptr))
        pixels.value?.rawValue?.toLong()
    }

    fun mapPlanes(): Planes? = memScoped {
        val pixels = alloc<COpaquePointerVar>()
        val layout = alloc<OH_NativeBuffer_Planes>()
        checkStatus("MapPlanes", OH_NativeBuffer_MapPlanes(handle, pixels.ptr, layout.ptr))
        val address = pixels.value?.rawValue?.toLong() ?: run {
            unmap()
            return@memScoped null
        }
        if (layout.planeCount > 4U) {
            unmap()
            error("OpenHarmony MapPlanes returned an invalid plane count: ${layout.planeCount}")
        }
        Planes(address, List(layout.planeCount.toInt()) { index ->
            val plane = layout.planes[index]
            Plane(plane.offset, plane.rowStride, plane.columnStride)
        })
    }

    fun mapAndGetConfig(): Mapping? = memScoped {
        val pixels = alloc<COpaquePointerVar>()
        val config = alloc<OH_NativeBuffer_Config>()
        checkStatus("MapAndGetConfig", OH_NativeBuffer_MapAndGetConfig(handle, pixels.ptr, config.ptr))
        val address = pixels.value?.rawValue?.toLong() ?: run {
            unmap()
            return@memScoped null
        }
        Mapping(address, config.snapshot())
    }

    fun unmap() {
        checkStatus("UnmapBuffer", OH_NativeBuffer_Unmap(handle))
    }

    fun getColorSpace(): OH_NativeBuffer_ColorSpace? = memScoped {
        val space = alloc<OH_NativeBuffer_ColorSpace.Var>()
        if (OH_NativeBuffer_GetColorSpace(handle, space.ptr) != 0) null else space.value
    }

    fun setColorSpace(space: OH_NativeBuffer_ColorSpace): Int = OH_NativeBuffer_SetColorSpace(handle, space)

    fun getMetadataValue(key: OH_NativeBuffer_MetadataKey): ByteArray? = memScoped {
        val size = alloc<IntVar>()
        val data = alloc<CPointerVar<UByteVar>>()
        if (OH_NativeBuffer_GetMetadataValue(handle, key, size.ptr, data.ptr) != 0) return@memScoped null
        val bytes = data.value ?: return@memScoped null
        try { bytes.readBytes(size.value.also { check(it >= 0) }) }
        finally { rachel_harmony_delete_metadata(bytes) }
    }

    fun setMetadataValue(key: OH_NativeBuffer_MetadataKey, value: ByteArray): Int = memScoped {
        val data = allocArray<UByteVar>(maxOf(value.size, 1))
        value.forEachIndexed { index, byte -> data[index] = byte.toUByte() }
        OH_NativeBuffer_SetMetadataValue(handle, key, value.size, data)
    }

    /** Returns the SDK unsupported code when the installed system lacks this API. */
    fun setDmaBufferName(name: String): Int = rachel_harmony_set_dma_buffer_name(handle, name)

    fun writeToParcel(parcelAddress: Long): Int = OH_NativeBuffer_WriteToParcel(handle, requireNotNull(parcelAddress.toCPointer<HarmonyIPCParcelType>()))

    companion object {
        fun alloc(config: Config): HarmonyNativeBuffer? = OH_NativeBuffer_Alloc(config.native())?.let(::HarmonyNativeBuffer)

        fun fromNativeWindowBuffer(windowBufferAddress: Long): HarmonyNativeBuffer = memScoped {
            val windowBuffer = requireNotNull(windowBufferAddress.toCPointer<OHNativeWindowBuffer>())
            val buffer = alloc<HarmonyNativeBufferHandleVar>()
            checkStatus("FromNativeWindowBuffer", OH_NativeBuffer_FromNativeWindowBuffer(windowBuffer, buffer.ptr))
            HarmonyNativeBuffer(checkNotNull(buffer.value))
        }

        fun isSupported(config: Config): Boolean? = memScoped {
            val supported = alloc<BooleanVar>()
            if (OH_NativeBuffer_IsSupported(config.native(), supported.ptr) != 0) null else supported.value
        }

        /** A buffer returned from the parcel owns a reference. Release it with [unreference]. */
        fun readFromParcel(parcelAddress: Long): HarmonyNativeBuffer? = memScoped {
            val parcel = requireNotNull(parcelAddress.toCPointer<HarmonyIPCParcelType>())
            val buffer = alloc<HarmonyNativeBufferHandleVar>()
            if (OH_NativeBuffer_ReadFromParcel(parcel, buffer.ptr) != 0) null else buffer.value?.let(::HarmonyNativeBuffer)
        }

        private fun Config.native(): CValue<OH_NativeBuffer_Config> = cValue {
            width = this@native.width
            height = this@native.height
            format = this@native.format
            usage = this@native.usage
            stride = this@native.stride
        }

        private fun checkStatus(operation: String, status: Int) {
            check(status == 0) { "OpenHarmony $operation failed ($status)" }
        }
    }
}

private fun OH_NativeBuffer_Config.snapshot() = HarmonyNativeBuffer.Config(width, height, format, usage, stride)
