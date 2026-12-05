package org.jetbrains.skiko

import cnames.structs.OH_NativeBuffer
import kotlinx.cinterop.COpaquePointerVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cValue
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import org.jetbrains.skia.impl.use
import platform.harmony.graphics.*
import platform.harmony.posix.close
import platform.harmony.posix.pthread_self

/**
 * A Skia surface attached to a public OpenHarmony native window. The host supplies the window
 * and its pixel size. All rendering and teardown run on the thread that attached it.
 */
class HarmonySkiaSurface private constructor(
    private val window: CPointer<OHNativeWindow>,
    val contentScale: Float,
    private val preference: GraphicsApi
) : AutoCloseable {
    private val thread = pthread_self()
    private var closed = false
    var vulkanFallbackReason: String? = null
        private set
    private var vulkan = if (preference == GraphicsApi.UNKNOWN || preference == GraphicsApi.VULKAN) {
        try { HarmonyVulkanSurface(window) }
        catch (failure: IllegalStateException) {
            if (preference == GraphicsApi.VULKAN) throw failure
            vulkanFallbackReason = failure.message
            null
        }
    } else null
    private var egl = if (vulkan == null) createEgl() else null

    val renderApi: GraphicsApi
        get() = when {
            vulkan != null -> GraphicsApi.VULKAN
            egl != null -> GraphicsApi.OPENGL
            else -> GraphicsApi.SOFTWARE_FAST
        }

    private fun createEgl(): HarmonyEglSurface? {
        if (preference == GraphicsApi.SOFTWARE_FAST) return null
        return runCatching { HarmonyEglSurface(window) }.getOrElse { failure ->
            if (preference == GraphicsApi.OPENGL) throw failure
            null
        }
    }

    fun render(width: Int, height: Int, draw: (Canvas) -> Unit) {
        checkThread()
        check(!closed)
        require(width in 1 .. 16384 && height in 1 .. 16384)
        vulkan?.let { backend ->
            val frame = backend.acquire(width, height)
            if (frame != null) {
                frame.use { draw(it.canvas) }
                if (backend.present()) return
            }
            val reason = lastVulkanError()
            if (preference == GraphicsApi.VULKAN) error(reason)
            vulkanFallbackReason = reason
            vulkan = null
            backend.close()
            egl = createEgl()
        }
        val backend = egl
        if (backend == null) renderRaster(width, height, draw)
        else backend.render(width, height, draw)
    }

    private fun renderRaster(width: Int, height: Int, draw: (Canvas) -> Unit) = memScoped {
        checkNative("SET_BUFFER_GEOMETRY", OH_NativeWindow_NativeWindowHandleOpt(window, SET_BUFFER_GEOMETRY.toInt(), width, height))
        checkNative("SET_FORMAT", OH_NativeWindow_NativeWindowHandleOpt(window, SET_FORMAT.toInt(), NATIVEBUFFER_PIXEL_FMT_RGBA_8888.toInt()))
        val usage = NATIVEBUFFER_USAGE_CPU_READ.toULong() or NATIVEBUFFER_USAGE_CPU_WRITE.toULong() or NATIVEBUFFER_USAGE_MEM_DMA.toULong()
        checkNative("SET_USAGE", OH_NativeWindow_NativeWindowHandleOpt(window, SET_USAGE.toInt(), usage))

        val bufferSlot = alloc<CPointerVar<OHNativeWindowBuffer>>()
        val fence = alloc<IntVar>()
        checkNative("RequestBuffer", OH_NativeWindow_NativeWindowRequestBuffer(window, bufferSlot.ptr, fence.ptr))
        val windowBuffer = checkNotNull(bufferSlot.value)
        var submitted = false
        try {
            checkNative("WaitForBuffer", harmonyWaitForBuffer(fence.value))
            val buffer = alloc<CPointerVar<OH_NativeBuffer>>()
            checkNative("FromNativeWindowBuffer", OH_NativeBuffer_FromNativeWindowBuffer(windowBuffer, buffer.ptr))
            val nativeBuffer = checkNotNull(buffer.value)
            val config = alloc<OH_NativeBuffer_Config>()
            OH_NativeBuffer_GetConfig(nativeBuffer, config.ptr)
            check(config.width >= width && config.height >= height && config.format == NATIVEBUFFER_PIXEL_FMT_RGBA_8888.toInt() &&
                config.stride >= width * 4) { "Unexpected OpenHarmony native buffer layout" }
            val pixels = alloc<COpaquePointerVar>()
            checkNative("MapBuffer", OH_NativeBuffer_Map(nativeBuffer, pixels.ptr))
            try {
                val info = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
                Surface.makeRasterDirect(info, checkNotNull(pixels.value).rawValue, config.stride).use { draw(it.canvas) }
            }
            finally {
                checkNative("UnmapBuffer", OH_NativeBuffer_Unmap(nativeBuffer))
            }
            checkNative("FlushBuffer", OH_NativeWindow_NativeWindowFlushBuffer(window, windowBuffer, -1, cValue<Region>()))
            submitted = true
        }
        finally {
            if (fence.value >= 0) close(fence.value)
            if (!submitted) OH_NativeWindow_NativeWindowAbortBuffer(window, windowBuffer)
        }
    }

    private fun checkThread() = check(thread == pthread_self()) { "A Skia surface belongs to its rendering thread" }

    override fun close() {
        checkThread()
        if (closed) return
        closed = true
        try {
            vulkan?.close()
            egl?.close()
        }
        finally { OH_NativeWindow_NativeObjectUnreference(window) }
    }

    companion object {
        fun attach(window: CPointer<OHNativeWindow>, contentScale: Float = 1f, preference: GraphicsApi = GraphicsApi.UNKNOWN): HarmonySkiaSurface {
            require(contentScale.isFinite() && contentScale > 0f)
            require(preference in setOf(GraphicsApi.UNKNOWN, GraphicsApi.VULKAN, GraphicsApi.OPENGL, GraphicsApi.SOFTWARE_FAST))
            checkNative("ReferenceWindow", OH_NativeWindow_NativeObjectReference(window))
            try { return HarmonySkiaSurface(window, contentScale, preference) }
            catch (failure: Throwable) {
                OH_NativeWindow_NativeObjectUnreference(window)
                throw failure
            }
        }
    }
}

private fun checkNative(operation: String, result: Int) {
    check(result == 0) { "OpenHarmony $operation failed ($result)" }
}
