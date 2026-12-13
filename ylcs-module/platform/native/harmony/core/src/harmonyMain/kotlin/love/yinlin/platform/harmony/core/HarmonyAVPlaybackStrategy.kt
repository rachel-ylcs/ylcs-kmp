@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyAVPlaybackStrategyType
import kotlinx.cinterop.*
import platform.harmony.media.*

class HarmonyAVPlaybackStrategy private constructor(private var handle: CPointer<HarmonyAVPlaybackStrategyType>?) : AutoCloseable {
    fun setPreferredWidth(width: Int): Int = OH_AVPlaybackStrategy_SetPreferredWidth(requireHandle(), width).toInt()

    fun setPreferredHeight(height: Int): Int = OH_AVPlaybackStrategy_SetPreferredHeight(requireHandle(), height).toInt()

    fun setPreferredBufferDuration(milliseconds: Int): Int =
        OH_AVPlaybackStrategy_SetPreferredBufferDuration(requireHandle(), milliseconds).toInt()

    fun setPreferredHdr(enabled: Boolean): Int = OH_AVPlaybackStrategy_SetPreferredHdr(requireHandle(), enabled).toInt()

    fun setPreferredSubtitleLanguage(language: String): Int =
        OH_AVPlaybackStrategy_SetPreferredSubtitleLanguage(requireHandle(), language).toInt()

    fun setPreferredAudioLanguage(language: String): Int =
        OH_AVPlaybackStrategy_SetPreferredAudioLanguage(requireHandle(), language).toInt()

    fun setMutedMediaType(type: HarmonyAVPlayer.MediaType): Int =
        OH_AVPlaybackStrategy_SetMutedMediaType(requireHandle(), type.native).toInt()

    fun setShowFirstFrameOnPrepare(enabled: Boolean): Int =
        OH_AVPlaybackStrategy_SetShowFirstFrameOnPrepare(requireHandle(), enabled).toInt()

    fun setThresholdForAutoQuickPlay(seconds: Double): Int =
        OH_AVPlaybackStrategy_SetThresholdForAutoQuickPlay(requireHandle(), seconds).toInt()

    fun setSuperResolutionEnable(enabled: Boolean): Int =
        OH_AVPlaybackStrategy_SetSuperResolutionEnable(requireHandle(), enabled).toInt()

    fun setPreferredBufferDurationForPlaying(seconds: Double): Int =
        OH_AVPlaybackStrategy_SetPreferredBufferDurationForPlaying(requireHandle(), seconds).toInt()

    fun setKeepDecodingOnMute(enabled: Boolean): Int =
        OH_AVPlaybackStrategy_SetKeepDecodingOnMute(requireHandle(), enabled).toInt()

    fun destroy(): Int {
        val current = handle ?: return HarmonyAVPlayer.Success
        val result = OH_AVPlaybackStrategy_Destroy(current).toInt()
        if (result == HarmonyAVPlayer.Success) handle = null
        return result
    }

    override fun close() { check(destroy() == HarmonyAVPlayer.Success) { "Could not destroy the playback strategy" } }

    internal fun requireHandle(): CPointer<HarmonyAVPlaybackStrategyType> = checkNotNull(handle) { "The playback strategy is destroyed" }

    companion object {
        fun create(): HarmonyAVPlaybackStrategy? = OH_AVPlaybackStrategy_Create()?.let(::HarmonyAVPlaybackStrategy)
    }
}
