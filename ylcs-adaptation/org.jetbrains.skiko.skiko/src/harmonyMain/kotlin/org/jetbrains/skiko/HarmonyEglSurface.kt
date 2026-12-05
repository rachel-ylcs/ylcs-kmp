package org.jetbrains.skiko

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toCValues
import kotlinx.cinterop.value
import org.jetbrains.skia.BackendRenderTarget
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.Surface
import org.jetbrains.skia.SurfaceColorFormat
import org.jetbrains.skia.SurfaceOrigin
import platform.harmony.graphics.*

internal class HarmonyEglSurface(window: CPointer<OHNativeWindow>) : AutoCloseable {
    private val display = eglGetDisplay(null) ?: eglFailure("eglGetDisplay")
    private val config: EGLConfig
    private val context: EGLContext
    private val windowSurface: EGLSurface
    private val skia: DirectContext
    private var frame: Surface? = null
    private var target: BackendRenderTarget? = null

    init {
        checkEgl("eglInitialize", eglInitialize(display, null, null))
        checkEgl("eglBindAPI", eglBindAPI(EGL_OPENGL_ES_API.toUInt()))
        config = memScoped {
            val config = alloc<EGLConfigVar>()
            val count = alloc<IntVar>()
            val attributes = intArrayOf(
                EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
                EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
                EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8,
                EGL_STENCIL_SIZE, 8, EGL_NONE
            )
            checkEgl("eglChooseConfig", eglChooseConfig(display, attributes.toCValues(), config.ptr, 1, count.ptr))
            check(count.value == 1) { "No OpenHarmony EGL configuration for RGBA8 and OpenGL ES 3" }
            checkNotNull(config.value)
        }
        context = eglCreateContext(display, config, null, intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE).toCValues())
            ?: eglFailure("eglCreateContext")
        windowSurface = eglCreateWindowSurface(display, config, window, null) ?: run {
            val error = eglGetError()
            eglDestroyContext(display, context)
            error("eglCreateWindowSurface failed (0x${error.toString(16)})")
        }
        try {
            skia = withCurrent { DirectContext.makeGL() }
        }
        catch (failure: Throwable) {
            eglDestroySurface(display, windowSurface)
            eglDestroyContext(display, context)
            throw failure
        }
    }

    fun render(width: Int, height: Int, draw: (Canvas) -> Unit) = withCurrent {
        val currentFrame = frame
        val surface = if (currentFrame != null && currentFrame.width == width && currentFrame.height == height) currentFrame else {
            currentFrame?.close()
            target?.close()
            frame = null
            target = null
            val backend = memScoped {
                val value = alloc<IntVar>()
                glGetIntegerv(GL_FRAMEBUFFER_BINDING.toUInt(), value.ptr)
                val framebuffer = value.value
                checkEgl("eglGetConfigAttrib", eglGetConfigAttrib(display, config, EGL_STENCIL_SIZE, value.ptr))
                val stencilBits = value.value
                checkEgl("eglGetConfigAttrib", eglGetConfigAttrib(display, config, EGL_SAMPLES, value.ptr))
                BackendRenderTarget.makeGL(width, height, value.value, stencilBits, framebuffer, GL_RGBA8)
            }
            target = backend
            checkNotNull(Surface.makeFromBackendRenderTarget(
                skia, backend, SurfaceOrigin.BOTTOM_LEFT, SurfaceColorFormat.RGBA_8888, null
            )) { "Skia could not wrap the OpenHarmony EGL surface" }.also { frame = it }
        }
        draw(surface.canvas)
        skia.flushAndSubmit(surface)
        checkEgl("eglSwapBuffers", eglSwapBuffers(display, windowSurface))
    }

    private inline fun <T> withCurrent(action: () -> T): T {
        val previousContext = eglGetCurrentContext()
        val previousDisplay = eglGetCurrentDisplay()
        val previousDraw = eglGetCurrentSurface(EGL_DRAW)
        val previousRead = eglGetCurrentSurface(EGL_READ)
        checkEgl("eglMakeCurrent", eglMakeCurrent(display, windowSurface, windowSurface, context))
        try { return action() }
        finally {
            checkEgl("eglMakeCurrent restore", eglMakeCurrent(previousDisplay ?: display, previousDraw, previousRead, previousContext))
        }
    }

    override fun close() {
        try {
            withCurrent {
                frame?.close()
                target?.close()
                skia.close()
            }
        }
        finally {
            eglDestroySurface(display, windowSurface)
            eglDestroyContext(display, context)
        }
    }
}

private fun checkEgl(operation: String, result: UInt) {
    if (result != EGL_TRUE.toUInt()) eglFailure(operation)
}

private fun eglFailure(operation: String): Nothing = error("$operation failed (0x${eglGetError().toString(16)})")
