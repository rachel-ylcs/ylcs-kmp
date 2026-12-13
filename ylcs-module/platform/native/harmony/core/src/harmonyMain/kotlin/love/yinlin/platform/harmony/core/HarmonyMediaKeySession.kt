@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyMediaKeySessionType
import love.yinlin.platform.harmony.interop.HarmonyMediaKeySystemType
import kotlinx.cinterop.*
import platform.harmony.media.*

class HarmonyMediaKeySession private constructor(
    private var system: CPointer<HarmonyMediaKeySystemType>?,
    private var session: CPointer<HarmonyMediaKeySessionType>?,
) : AutoCloseable {
    enum class ProtectionLevel(internal val native: DRM_ContentProtectionLevel) {
        Unknown(CONTENT_PROTECTION_LEVEL_UNKNOWN),
        Software(CONTENT_PROTECTION_LEVEL_SW_CRYPTO),
        Hardware(CONTENT_PROTECTION_LEVEL_HW_CRYPTO),
        EnhancedHardware(CONTENT_PROTECTION_LEVEL_ENHANCED_HW_CRYPTO),
    }

    internal fun requireHandle(): CPointer<HarmonyMediaKeySessionType> = checkNotNull(session) { "The media key session is closed" }

    fun destroy(): Int {
        session?.let {
            val status = OH_MediaKeySession_Destroy(it).toInt()
            if (status != DRM_ERR_OK.toInt()) return status
            session = null
        }
        val keySystem = system ?: return DRM_ERR_OK.toInt()
        val status = OH_MediaKeySystem_Destroy(keySystem).toInt()
        if (status == DRM_ERR_OK.toInt()) system = null
        return status
    }

    override fun close() { check(destroy() == DRM_ERR_OK.toInt()) { "Could not destroy the media key session" } }

    companion object {
        fun create(systemName: String, protectionLevel: ProtectionLevel): HarmonyMediaKeySession? = memScoped {
            require('\u0000' !in systemName)
            val systemOutput = alloc<CPointerVar<HarmonyMediaKeySystemType>>()
            if (OH_MediaKeySystem_Create(systemName, systemOutput.ptr).toInt() != DRM_ERR_OK.toInt()) return@memScoped null
            val system = systemOutput.value ?: return@memScoped null
            val sessionOutput = alloc<CPointerVar<HarmonyMediaKeySessionType>>()
            val level = alloc<DRM_ContentProtectionLevelVar> { value = protectionLevel.native }
            if (OH_MediaKeySystem_CreateMediaKeySession(system, level.ptr, sessionOutput.ptr).toInt() == DRM_ERR_OK.toInt()) {
                sessionOutput.value?.let { return@memScoped HarmonyMediaKeySession(system, it) }
            }
            OH_MediaKeySystem_Destroy(system)
            null
        }
    }
}
