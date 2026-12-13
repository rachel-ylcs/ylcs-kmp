package org.jetbrains.skiko

import kotlinx.cinterop.*
import love.yinlin.platform.harmony.core.HarmonyNativeBuffer
import love.yinlin.platform.harmony.core.HarmonyNativeWindow
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import org.jetbrains.skia.impl.use
import platform.harmony.graphics.*
import platform.harmony.posix.close
import platform.harmony.posix.pthread_self
import kotlin.native.internal.NativePtr

class HarmonySkiaSurface private constructor(
    private val window: HarmonyNativeWindow,
    val contentScale: Float,
    private val preference: GraphicsApi,
    transparent: Boolean,
) : AutoCloseable {
    private val thread = pthread_self()
    private var closed = false
    var vulkanFallbackReason: String? = null
        private set
    private var vulkan = if (preference == GraphicsApi.UNKNOWN || preference == GraphicsApi.VULKAN) {
        try { window.withNativeHandle { HarmonyVulkanSurface(it.reinterpret(), transparent) } }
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
        return runCatching { window.withNativeHandle { HarmonyEglSurface(it.reinterpret()) } }.getOrElse { failure ->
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

    private fun renderRaster(width: Int, height: Int, draw: (Canvas) -> Unit) {
        checkNative("SET_BUFFER_GEOMETRY", window.setBufferGeometry(width, height))
        checkNative("SET_FORMAT", window.setFormat(NATIVEBUFFER_PIXEL_FMT_RGBA_8888.toInt()))
        val usage = NATIVEBUFFER_USAGE_CPU_READ.toULong() or NATIVEBUFFER_USAGE_CPU_WRITE.toULong() or NATIVEBUFFER_USAGE_MEM_DMA.toULong()
        checkNative("SET_USAGE", window.setUsage(usage))

        val request = window.requestBuffer()
        var submitted = false
        try {
            checkNative("WaitForBuffer", harmonyWaitForBuffer(request.fence))
            val buffer = HarmonyNativeBuffer.fromNativeWindowBuffer(request.buffer.address)
            val config = buffer.getConfig()
            check(config.width >= width && config.height >= height && config.isRgba8888 && config.stride >= width * 4) {
                "Unexpected OpenHarmony native buffer layout"
            }
            val pixelsAddress = buffer.map()
            try {
                val info = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
                Surface.makeRasterDirect(info, NativePtr.NULL + checkNotNull(pixelsAddress), config.stride).use { draw(it.canvas) }
            }
            finally { buffer.unmap() }
            checkNative("FlushBuffer", window.flushBuffer(request.buffer))
            submitted = true
        }
        finally {
            if (request.fence >= 0) close(request.fence)
            if (!submitted) window.abortBuffer(request.buffer)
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
        finally { window.unreference() }
    }

    companion object {
        fun attach(
            window: CPointer<OHNativeWindow>,
            contentScale: Float = 1f,
            preference: GraphicsApi = GraphicsApi.UNKNOWN,
            transparent: Boolean = false,
        ): HarmonySkiaSurface {
            require(contentScale.isFinite() && contentScale > 0f)
            require(preference in setOf(GraphicsApi.UNKNOWN, GraphicsApi.VULKAN, GraphicsApi.OPENGL, GraphicsApi.SOFTWARE_FAST))
            val nativeWindow = HarmonyNativeWindow.fromNative(window)
            checkNative("ReferenceWindow", nativeWindow.reference())
            try { return HarmonySkiaSurface(nativeWindow, contentScale, preference, transparent) }
            catch (failure: Throwable) {
                nativeWindow.unreference()
                throw failure
            }
        }
    }
}

private fun checkNative(operation: String, result: Int) {
    check(result == 0) { "OpenHarmony $operation failed ($result)" }
}
