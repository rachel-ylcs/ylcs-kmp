@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.arkts

import kotlinx.cinterop.*
import love.yinlin.platform.harmony.core.HarmonyResourceManager
import love.yinlin.platform.harmony.core.HarmonyResourceManager.ColorMode
import love.yinlin.platform.harmony.core.HarmonyResourceManager.Configuration
import love.yinlin.platform.harmony.core.HarmonyResourceManager.RawFile64
import love.yinlin.platform.harmony.core.HarmonyResourceManager.SeekOrigin
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi
import platform.harmony.posix.SEEK_CUR
import platform.harmony.posix.SEEK_END
import platform.harmony.posix.SEEK_SET
import platform.harmony.resources.*

fun HarmonyResourceManager.Companion.initNativeResourceManager(napi: HarmonyNapi, resources: ArkValue): HarmonyResourceManager? = napi.withNativeValue(resources) { env, value ->
    OH_ResourceManager_InitNativeResourceManager(env.reinterpret(), value.reinterpret())?.let(::NativeHarmonyResourceManager)
}

private class NativeHarmonyResourceManager(private var handle: HarmonyResourceManagerHandle?) : HarmonyResourceManager {
    override fun openRawFile64(path: String): RawFile64? {
        require('\u0000' !in path) { "A rawfile path cannot contain NUL" }
        return OH_ResourceManager_OpenRawFile64(requireHandle(), path)?.let { NativeRawFile64(this, it) }
    }

    override fun getRawFileSize64(file: RawFile64): Long = OH_ResourceManager_GetRawFileSize64(file.requireHandle())

    override fun seekRawFile64(file: RawFile64, offset: Long, origin: SeekOrigin): Int {
        val whence = when (origin) {
            SeekOrigin.Start -> SEEK_SET
            SeekOrigin.Current -> SEEK_CUR
            SeekOrigin.End -> SEEK_END
        }
        return OH_ResourceManager_SeekRawFile64(file.requireHandle(), offset, whence)
    }

    override fun readRawFile64(file: RawFile64, destination: ByteArray, offset: Int, length: Int): Long {
        val raw = file.requireHandle()
        require(offset in 0 .. destination.size && length in 0 .. destination.size - offset) { "Invalid rawfile destination range" }
        if (length == 0) return 0L
        return destination.usePinned { OH_ResourceManager_ReadRawFile64(raw, it.addressOf(offset), length.toLong()) }
    }

    override fun closeRawFile64(file: RawFile64) {
        val raw = requireRawFile(file)
        val pointer = raw.handle ?: return
        raw.handle = null
        OH_ResourceManager_CloseRawFile64(pointer)
    }

    override fun getResourceConfiguration(): Configuration? {
        val manager = requireHandle()
        val configuration = nativeHeap.alloc<ResourceManager_Configuration>().ptr
        if (OH_ResourceManager_GetResourceConfiguration(manager, configuration) != SUCCESS) {
            nativeHeap.free(configuration)
            return null
        }
        return NativeConfiguration(this, configuration)
    }

    override fun releaseConfiguration(configuration: Configuration): Int {
        require(configuration is NativeConfiguration && configuration.owner === this) { "The configuration belongs to another resource manager" }
        val pointer = configuration.handle ?: return SUCCESS.toInt()
        configuration.handle = null
        return try { OH_ResourceManager_ReleaseConfiguration(pointer).toInt() }
        finally { nativeHeap.free(pointer) }
    }

    override fun releaseNativeResourceManager() {
        val manager = handle ?: return
        handle = null
        OH_ResourceManager_ReleaseNativeResourceManager(manager)
    }

    private fun requireHandle(): HarmonyResourceManagerHandle = checkNotNull(handle) { "The Harmony resource manager is closed" }

    private fun requireRawFile(file: RawFile64): NativeRawFile64 {
        require(file is NativeRawFile64 && file.owner === this) { "The rawfile belongs to another resource manager" }
        return file
    }

    private fun RawFile64.requireHandle(): HarmonyRawFileHandle = checkNotNull(requireRawFile(this).handle) { "The rawfile is closed" }

    private class NativeRawFile64(val owner: NativeHarmonyResourceManager, var handle: HarmonyRawFileHandle?) : RawFile64

    private class NativeConfiguration(
        val owner: NativeHarmonyResourceManager,
        var handle: CPointer<ResourceManager_Configuration>?,
    ) : Configuration {
        private val configuration get() = checkNotNull(handle) { "The resource configuration is released" }.pointed

        override val direction: Int get() = configuration.direction.toInt()
        override val locale: String? get() = configuration.locale?.toKString()
        override val deviceType: Int get() = configuration.deviceType.toInt()
        override val screenDensity: Int get() = configuration.screenDensity.toInt()
        override val mcc: UInt get() = configuration.mcc
        override val mnc: UInt get() = configuration.mnc
        override val colorMode: ColorMode get() = when (configuration.colorMode) {
            COLOR_MODE_DARK -> ColorMode.Dark
            COLOR_MODE_LIGHT -> ColorMode.Light
            else -> ColorMode.Unknown
        }
    }
}
