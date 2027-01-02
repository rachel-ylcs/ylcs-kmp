@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import love.yinlin.platform.harmony.interop.HarmonyIPCParcelType
import love.yinlin.platform.harmony.interop.rachel_harmony_delete_metadata
import platform.harmony.graphics.*

inline value class HarmonyNativeWindow private constructor(private val handle: COpaquePointer) {
    data class Request(val buffer: HarmonyNativeWindowBuffer, val fence: Int)

    data class LastFlushed(val buffer: HarmonyNativeWindowBuffer, val fence: Int, val matrix: FloatArray) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false

            other as LastFlushed

            if (fence != other.fence) return false
            if (buffer != other.buffer) return false
            if (!matrix.contentEquals(other.matrix)) return false

            return true
        }

        override fun hashCode(): Int {
            var result = fence
            result = 31 * result + buffer.hashCode()
            result = 31 * result + matrix.contentHashCode()
            return result
        }
    }

    data class HdrMetaData(val key: UInt, val value: Float)

    private val window: CPointer<OHNativeWindow> get() = handle.reinterpret()

    fun <T> withNativeHandle(block: (COpaquePointer) -> T): T = block(handle)

    fun handleOpt(operation: Int): Int = OH_NativeWindow_NativeWindowHandleOpt(window, operation)

    fun handleOpt(operation: Int, value: Int): Int = OH_NativeWindow_NativeWindowHandleOpt(window, operation, value)

    fun handleOpt(operation: Int, value: ULong): Int = OH_NativeWindow_NativeWindowHandleOpt(window, operation, value)

    fun handleOpt(operation: Int, first: Int, second: Int): Int = OH_NativeWindow_NativeWindowHandleOpt(window, operation, first, second)

    fun setBufferGeometry(width: Int, height: Int): Int = handleOpt(SET_BUFFER_GEOMETRY.toInt(), width, height)

    fun setFormat(format: Int): Int = handleOpt(SET_FORMAT.toInt(), format)

    fun setUsage(usage: ULong): Int = handleOpt(SET_USAGE.toInt(), usage)

    fun requestBuffer(): Request = memScoped {
        val buffer = alloc<CPointerVar<OHNativeWindowBuffer>>()
        val fence = alloc<IntVar>()
        checkStatus("RequestBuffer", OH_NativeWindow_NativeWindowRequestBuffer(window, buffer.ptr, fence.ptr))
        val leased = checkNotNull(buffer.value) { "OpenHarmony RequestBuffer returned no buffer" }
        Request(HarmonyNativeWindowBuffer(leased), fence.value)
    }

    fun flushBuffer(buffer: HarmonyNativeWindowBuffer, fence: Int = -1): Int = memScoped {
        OH_NativeWindow_NativeWindowFlushBuffer(window, buffer.handle, fence, cValue<Region>())
    }

    fun abortBuffer(buffer: HarmonyNativeWindowBuffer): Int = OH_NativeWindow_NativeWindowAbortBuffer(window, buffer.handle)

    fun reference(): Int = OH_NativeWindow_NativeObjectReference(window)

    fun unreference(): Int = OH_NativeWindow_NativeObjectUnreference(window)

    fun getNativeObjectMagic(): Int? {
        val magic = OH_NativeWindow_GetNativeObjectMagic(window)
        return if (magic < 0) null else magic
    }

    fun getSurfaceId(): ULong? = memScoped {
        val id = alloc<ULongVar>()
        if (OH_NativeWindow_GetSurfaceId(window, id.ptr) != 0) null else id.value
    }

    fun getColorSpace(): OH_NativeBuffer_ColorSpace? = memScoped {
        val space = alloc<OH_NativeBuffer_ColorSpace.Var>()
        if (OH_NativeWindow_GetColorSpace(window, space.ptr) != 0) null else space.value
    }

    fun setColorSpace(space: OH_NativeBuffer_ColorSpace): Int = OH_NativeWindow_SetColorSpace(window, space)

    fun setMetadataValue(key: OH_NativeBuffer_MetadataKey, value: ByteArray): Int = memScoped {
        val data = allocArray<UByteVar>(maxOf(value.size, 1))
        value.forEachIndexed { index, byte -> data[index] = byte.toUByte() }
        OH_NativeWindow_SetMetadataValue(window, key, value.size, data)
    }

    fun getMetadataValue(key: OH_NativeBuffer_MetadataKey): ByteArray? = memScoped {
        val size = alloc<IntVar>()
        val data = alloc<CPointerVar<UByteVar>>()
        if (OH_NativeWindow_GetMetadataValue(window, key, size.ptr, data.ptr) != 0) return@memScoped null
        val bytes = data.value ?: return@memScoped null
        try { bytes.readBytes(size.value.also { check(it >= 0) }) }
        finally { rachel_harmony_delete_metadata(bytes) }
    }

    fun set3DMetadataValue(key: OH_NativeBuffer_3D_MetadataKey, value: ByteArray): Int = memScoped {
        val data = allocArray<UByteVar>(maxOf(value.size, 1))
        value.forEachIndexed { index, byte -> data[index] = byte.toUByte() }
        OH_NativeWindow_Set3DMetadataValue(window, key, value.size, data)
    }

    fun get3DMetadataValue(key: OH_NativeBuffer_3D_MetadataKey): ByteArray? = memScoped {
        val size = alloc<IntVar>()
        val data = alloc<CPointerVar<UByteVar>>()
        if (OH_NativeWindow_Get3DMetadataValue(window, key, size.ptr, data.ptr) != 0) return@memScoped null
        val bytes = data.value ?: return@memScoped null
        try { bytes.readBytes(size.value.also { check(it >= 0) }) }
        finally { rachel_harmony_delete_metadata(bytes) }
    }

    fun setMetaData(sequence: UInt, values: List<HdrMetaData>): Int = memScoped {
        val entries = allocArray<OHHDRMetaData>(maxOf(values.size, 1))
        values.forEachIndexed { index, (val key, val value) ->
            entries[index].key = key
            entries[index].value = value
        }
        OH_NativeWindow_NativeWindowSetMetaData(window, sequence, values.size, entries)
    }

    fun setMetaDataSet(sequence: UInt, key: OHHDRMetadataKey, value: ByteArray): Int = memScoped {
        val data = allocArray<UByteVar>(maxOf(value.size, 1))
        value.forEachIndexed { index, byte -> data[index] = byte.toUByte() }
        OH_NativeWindow_NativeWindowSetMetaDataSet(window, sequence, key, value.size, data)
    }

    fun setScalingMode(sequence: UInt, mode: OHScalingMode): Int = OH_NativeWindow_NativeWindowSetScalingMode(window, sequence, mode)

    fun setScalingModeV2(mode: OHScalingModeV2): Int = OH_NativeWindow_NativeWindowSetScalingModeV2(window, mode)

    fun setTunnelHandle(fd: Int): Int = memScoped {
        val data = alloc<OHExtDataHandle>()
        data.fd = fd
        data.reserveInts = 0u
        OH_NativeWindow_NativeWindowSetTunnelHandle(window, data.ptr)
    }

    fun attachBuffer(buffer: HarmonyNativeWindowBuffer): Int = OH_NativeWindow_NativeWindowAttachBuffer(window, buffer.handle)

    fun detachBuffer(buffer: HarmonyNativeWindowBuffer): Int = OH_NativeWindow_NativeWindowDetachBuffer(window, buffer.handle)

    fun getLastFlushedBuffer(): LastFlushed? = readLastFlushed(::OH_NativeWindow_GetLastFlushedBuffer)

    fun getLastFlushedBufferV2(): LastFlushed? = readLastFlushed(::OH_NativeWindow_GetLastFlushedBufferV2)

    fun lockBuffer(): HarmonyNativeWindowBuffer? = memScoped {
        val buffer = alloc<CPointerVar<OHNativeWindowBuffer>>()
        if (OH_NativeWindow_LockBuffer(window, cValue<Region>(), buffer.ptr) != 0) null else buffer.value?.let(::HarmonyNativeWindowBuffer)
    }

    fun unlockAndFlushBuffer(): Int = OH_NativeWindow_UnlockAndFlushBuffer(window)

    fun setBufferHold() = OH_NativeWindow_SetBufferHold(window)

    fun cleanCache(): Int = OH_NativeWindow_CleanCache(window)

    fun preAllocBuffers(count: UInt): Int = OH_NativeWindow_PreAllocBuffers(window, count)

    fun writeToParcel(parcelAddress: Long): Int =
        OH_NativeWindow_WriteToParcel(window, requireNotNull(parcelAddress.toCPointer<HarmonyIPCParcelType>()))

    fun destroy() = OH_NativeWindow_DestroyNativeWindow(window)

    private fun readLastFlushed(read: (CValuesRef<OHNativeWindow>?, CValuesRef<CPointerVar<OHNativeWindowBuffer>>?, CValuesRef<IntVar>?, CValuesRef<FloatVar>?) -> Int): LastFlushed? = memScoped {
        val buffer = alloc<CPointerVar<OHNativeWindowBuffer>>()
        val fence = alloc<IntVar>()
        val matrix = allocArray<FloatVar>(16)
        if (read(window, buffer.ptr, fence.ptr, matrix) != 0) return@memScoped null
        val flushed = buffer.value ?: return@memScoped null
        LastFlushed(HarmonyNativeWindowBuffer(flushed), fence.value, FloatArray(16) { index -> matrix[index] })
    }

    companion {
        fun fromNative(handle: COpaquePointer): HarmonyNativeWindow = HarmonyNativeWindow(handle)

        fun create(surface: COpaquePointer?): HarmonyNativeWindow? = OH_NativeWindow_CreateNativeWindow(surface)?.let { HarmonyNativeWindow(it) }

        fun createFromSurfaceId(surfaceId: ULong): HarmonyNativeWindow? = memScoped {
            val window = alloc<CPointerVar<OHNativeWindow>>()
            if (OH_NativeWindow_CreateNativeWindowFromSurfaceId(surfaceId, window.ptr) != 0) return@memScoped null
            window.value?.let { HarmonyNativeWindow(it) }
        }

        fun readFromParcel(parcelAddress: Long): HarmonyNativeWindow? = memScoped {
            val parcel = requireNotNull(parcelAddress.toCPointer<HarmonyIPCParcelType>())
            val result = alloc<CPointerVar<OHNativeWindow>>()
            if (OH_NativeWindow_ReadFromParcel(parcel, result.ptr) != 0) null else result.value?.let(::HarmonyNativeWindow)
        }

        private fun checkStatus(operation: String, status: Int) {
            check(status == 0) { "OpenHarmony $operation failed ($status)" }
        }
    }
}
