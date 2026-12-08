package org.jetbrains.skiko

import kotlinx.cinterop.*
import org.jetbrains.skia.ExternalSymbolName
import org.jetbrains.skia.ForceNativeThreadState
import org.jetbrains.skia.Surface
import org.jetbrains.skia.impl.NativePointer
import org.jetbrains.skia.impl.Native.Companion.NullPointer
import platform.harmony.graphics.OHNativeWindow

internal class HarmonyVulkanSurface(window: CPointer<OHNativeWindow>, transparent: Boolean) : AutoCloseable {
    private val handle = createWindow(window.rawValue, transparent)

    init { check(handle != NullPointer) { lastVulkanError() } }

    fun acquire(width: Int, height: Int): Surface? {
        val surface = acquireFrame(handle, width, height, true)
        return if (surface == NullPointer) null else Surface(surface)
    }

    fun present(): Boolean = presentFrame(handle)

    override fun close() = destroyWindow(handle)
}

internal fun lastVulkanError(): String =
    interpretCPointer<ByteVar>(vulkanError())?.toKString()?.takeIf { it.isNotBlank() } ?: "OpenHarmony Vulkan rendering failed"

@ExternalSymbolName("RachelOhosVulkanWindow_Create")
@ForceNativeThreadState
private external fun createWindow(window: NativePointer, transparent: Boolean): NativePointer

@ExternalSymbolName("RachelVulkanWindow_Destroy")
@ForceNativeThreadState
private external fun destroyWindow(window: NativePointer)

@ExternalSymbolName("RachelVulkanWindow_Acquire")
@ForceNativeThreadState
private external fun acquireFrame(window: NativePointer, width: Int, height: Int, vsync: Boolean): NativePointer

@ExternalSymbolName("RachelVulkanWindow_Present")
@ForceNativeThreadState
private external fun presentFrame(window: NativePointer): Boolean

@ExternalSymbolName("RachelVulkanWindow_LastError")
private external fun vulkanError(): NativePointer
