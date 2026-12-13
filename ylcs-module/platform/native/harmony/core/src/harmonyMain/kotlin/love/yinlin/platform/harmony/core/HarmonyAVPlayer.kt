@file:OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyAVBufferType
import love.yinlin.platform.harmony.interop.HarmonyAVFormatType
import love.yinlin.platform.harmony.interop.HarmonyAVPlayerVideoOutputType
import love.yinlin.platform.harmony.interop.HarmonyAVSeiMessageArrayType
import kotlinx.cinterop.*
import platform.harmony.media.*
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.update

/** The owner serializes the player operations and releases the player when finished. */
class HarmonyAVPlayer private constructor(private var handle: HarmonyAVPlayerHandle?) {
    enum class State(internal val native: AVPlayerState) {
        Idle(AV_IDLE), Initialized(AV_INITIALIZED), Prepared(AV_PREPARED), Playing(AV_PLAYING),
        Paused(AV_PAUSED), Stopped(AV_STOPPED), Completed(AV_COMPLETED), Released(AV_RELEASED), Error(AV_ERROR),
    }

    enum class SeekMode(internal val native: AVPlayerSeekMode) {
        NextSync(AV_SEEK_NEXT_SYNC), PreviousSync(AV_SEEK_PREVIOUS_SYNC), Closest(AV_SEEK_CLOSEST), Continuous(AV_SEEK_CONTINUOUS),
    }

    enum class AudioUsage(internal val native: OH_AudioStream_Usage) {
        Unknown(AUDIOSTREAM_USAGE_UNKNOWN), Music(AUDIOSTREAM_USAGE_MUSIC), VoiceCommunication(AUDIOSTREAM_USAGE_VOICE_COMMUNICATION),
        VoiceAssistant(AUDIOSTREAM_USAGE_VOICE_ASSISTANT), Alarm(AUDIOSTREAM_USAGE_ALARM), VoiceMessage(AUDIOSTREAM_USAGE_VOICE_MESSAGE),
        Ringtone(AUDIOSTREAM_USAGE_RINGTONE), Notification(AUDIOSTREAM_USAGE_NOTIFICATION), Accessibility(AUDIOSTREAM_USAGE_ACCESSIBILITY),
        Movie(AUDIOSTREAM_USAGE_MOVIE), Game(AUDIOSTREAM_USAGE_GAME), Audiobook(AUDIOSTREAM_USAGE_AUDIOBOOK),
        Navigation(AUDIOSTREAM_USAGE_NAVIGATION), VideoCommunication(AUDIOSTREAM_USAGE_VIDEO_COMMUNICATION),
    }

    enum class InterruptMode(internal val native: OH_AudioInterrupt_Mode) {
        Share(AUDIOSTREAM_INTERRUPT_MODE_SHARE), Independent(AUDIOSTREAM_INTERRUPT_MODE_INDEPENDENT),
    }

    enum class PlaybackSpeed(internal val native: AVPlaybackSpeed) {
        X0125(AV_SPEED_FORWARD_0_125_X), X025(AV_SPEED_FORWARD_0_25_X), X050(AV_SPEED_FORWARD_0_50_X),
        X075(AV_SPEED_FORWARD_0_75_X), X100(AV_SPEED_FORWARD_1_00_X), X125(AV_SPEED_FORWARD_1_25_X),
        X150(AV_SPEED_FORWARD_1_50_X), X175(AV_SPEED_FORWARD_1_75_X), X200(AV_SPEED_FORWARD_2_00_X), X300(AV_SPEED_FORWARD_3_00_X),
    }

    enum class AudioEffectMode(internal val native: OH_AudioStream_AudioEffectMode) {
        None(EFFECT_NONE), Default(EFFECT_DEFAULT),
    }

    enum class VolumeMode(internal val native: OH_AudioStream_VolumeMode) {
        SystemGlobal(AUDIOSTREAM_VOLUMEMODE_SYSTEM_GLOBAL), AppIndividual(AUDIOSTREAM_VOLUMEMODE_APP_INDIVIDUAL),
    }

    enum class MediaType(internal val native: OH_MediaType) {
        Audio(MEDIA_TYPE_AUD), Video(MEDIA_TYPE_VID), Subtitle(MEDIA_TYPE_SUBTITLE),
        TimedMetadata(MEDIA_TYPE_TIMED_METADATA), Auxiliary(MEDIA_TYPE_AUXILIARY),
    }

    enum class TrackSwitchMode(internal val native: AVPlayerTrackSwitchMode) {
        Smooth(AV_TRACK_SWITCH_MODE_SMOOTH), Segment(AV_TRACK_SWITCH_MODE_SEGMENT), Closest(AV_TRACK_SWITCH_MODE_CLOSEST),
    }

    data class StateResult(val status: Int, val state: State?)

    data class ProtectionSystemHeader(val uuid: ByteArray, val data: ByteArray) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false

            other as ProtectionSystemHeader

            if (!uuid.contentEquals(other.uuid)) return false
            if (!data.contentEquals(other.data)) return false

            return true
        }

        override fun hashCode(): Int {
            var result = uuid.contentHashCode()
            result = 31 * result + data.contentHashCode()
            return result
        }
    }

    /** Output is owned by the SDK and expires on player reset or release. */
    class VideoOutput internal constructor(
        private val owner: HarmonyAVPlayer,
        private val generation: Long,
        private val handle: CPointer<HarmonyAVPlayerVideoOutputType>,
    ) {
        fun getNewestVideoSample(): Int {
            check(owner.handle != null && owner.outputGeneration == generation) { "The video output is no longer valid" }
            return OH_AVPlayerVideoOutput_GetNewestVideoSample(handle).toInt()
        }
    }

    private val token = nextToken.fetchAndAdd(1)
    private var outputGeneration = 0L
    private var dataSource: CPointer<OH_AVDataSourceExt>? = null
    private val readData = AtomicReference<((Long, ByteArray) -> Int)?>(null)
    private val legacyInfo = AtomicReference<((Int, Int) -> Unit)?>(null)
    private val legacyError = AtomicReference<((Int, String?) -> Unit)?>(null)
    private val keySystemInfo = AtomicReference<((List<ProtectionSystemHeader>) -> Unit)?>(null)
    private val info = AtomicReference<((Int, HarmonyAVFormat?) -> Unit)?>(null)
    private val amplitude = AtomicReference<((DoubleArray) -> Unit)?>(null)
    private val sei = AtomicReference<((List<HarmonyAVFormat?>, Int) -> Unit)?>(null)
    private val pcmOutput = AtomicReference<((HarmonyAVBuffer) -> Unit)?>(null)
    private val pcmProcessor = AtomicReference<((HarmonyAVBuffer) -> Unit)?>(null)

    fun setURLSource(url: String): Int {
        require('\u0000' !in url)
        return OH_AVPlayer_SetURLSource(requireHandle(), url).toInt()
    }

    fun setFDSource(fd: Int, offset: Long, size: Long): Int = OH_AVPlayer_SetFDSource(requireHandle(), fd, offset, size).toInt()

    /** Return the number of bytes written to the array or a negative SDK data source result. */
    fun setDataSource(size: Long, readAt: (position: Long, destination: ByteArray) -> Int): Int {
        val player = requireHandle()
        check(dataSource == null) { "Reset the player before replacing the data source" }
        val source = nativeHeap.alloc<OH_AVDataSourceExt> {
            this.size = size
            this.readAt = readAtCallback
        }.ptr
        val status = register(readData, readAt) {
            OH_AVPlayer_SetDataSource(player, source, context).toInt()
        }
        if (status == Success) dataSource = source
        else nativeHeap.free(source)
        return status
    }

    /** Keep the source open while it is attached to the player. */
    fun setMediaSource(source: HarmonyAVMediaSource): Int =
        OH_AVPlayer_SetMediaSource(requireHandle(), source.requireHandle()).toInt()

    fun prepare(): Int = OH_AVPlayer_Prepare(requireHandle()).toInt()

    fun play(): Int = OH_AVPlayer_Play(requireHandle()).toInt()

    fun pause(): Int = OH_AVPlayer_Pause(requireHandle()).toInt()

    fun stop(): Int = OH_AVPlayer_Stop(requireHandle()).toInt()

    fun reset(): Int {
        val status = OH_AVPlayer_Reset(requireHandle()).toInt()
        if (status == Success) {
            clearDataSource()
            outputGeneration++
        }
        return status
    }

    /** A callback-backed data source must be released with [releaseSync] or detached with [reset] first. */
    fun release(): Int {
        check(dataSource == null) { "Use releaseSync while a callback-backed data source is attached" }
        return release(::OH_AVPlayer_Release)
    }

    fun releaseSync(): Int = release(::OH_AVPlayer_ReleaseSync)

    fun setVolume(left: Float, right: Float): Int = OH_AVPlayer_SetVolume(requireHandle(), left, right).toInt()

    fun seek(milliseconds: Int, mode: SeekMode): Int = OH_AVPlayer_Seek(requireHandle(), milliseconds, mode.native).toInt()

    fun getCurrentTime(): Int? = readInt { OH_AVPlayer_GetCurrentTime(requireHandle(), it) }

    fun getVideoWidth(): Int? = readInt { OH_AVPlayer_GetVideoWidth(requireHandle(), it) }

    fun getVideoHeight(): Int? = readInt { OH_AVPlayer_GetVideoHeight(requireHandle(), it) }

    fun getDuration(): Int? = readInt { OH_AVPlayer_GetDuration(requireHandle(), it) }

    fun getMediaDescription(): HarmonyAVFormat? = OH_AVPlayer_GetMediaDescription(requireHandle())?.let { HarmonyAVFormat(it) }

    fun getTrackDescription(index: UInt): HarmonyAVFormat? = OH_AVPlayer_GetTrackDescription(requireHandle(), index)?.let { HarmonyAVFormat(it) }

    fun getTrackFormat(index: UInt): HarmonyAVFormat? = OH_AVPlayer_GetTrackFormat(requireHandle(), index)?.let { HarmonyAVFormat(it) }

    fun getPlaybackInfo(): HarmonyAVFormat? = OH_AVPlayer_GetPlaybackInfo(requireHandle())?.let { HarmonyAVFormat(it) }

    fun getPlaybackStatisticMetrics(): HarmonyAVFormat? =
        OH_AVPlayer_GetPlaybackStatisticMetrics(requireHandle())?.let { HarmonyAVFormat(it) }

    fun getState(): StateResult = memScoped {
        val output = alloc<AVPlayerStateVar>()
        val status = OH_AVPlayer_GetState(requireHandle(), output.ptr).toInt()
        StateResult(status, if (status == Success) State.entries.firstOrNull { it.native == output.value } else null)
    }

    fun getPlaybackRate(): Float? = memScoped {
        val output = alloc<FloatVar>()
        if (OH_AVPlayer_GetPlaybackRate(requireHandle(), output.ptr).toInt() == Success) output.value else null
    }

    fun setPlaybackRate(rate: Float): Int = OH_AVPlayer_SetPlaybackRate(requireHandle(), rate).toInt()

    fun getPlaybackSpeed(): PlaybackSpeed? = memScoped {
        val output = alloc<AVPlaybackSpeedVar>()
        if (OH_AVPlayer_GetPlaybackSpeed(requireHandle(), output.ptr).toInt() != Success) return@memScoped null
        PlaybackSpeed.entries.firstOrNull { it.native == output.value }
    }

    fun setPlaybackSpeed(speed: PlaybackSpeed): Int = OH_AVPlayer_SetPlaybackSpeed(requireHandle(), speed.native).toInt()

    fun setAudioRendererInfo(usage: AudioUsage): Int = OH_AVPlayer_SetAudioRendererInfo(requireHandle(), usage.native).toInt()

    fun setAudioInterruptMode(mode: InterruptMode): Int = OH_AVPlayer_SetAudioInterruptMode(requireHandle(), mode.native).toInt()

    fun setAudioEffectMode(mode: AudioEffectMode): Int = OH_AVPlayer_SetAudioEffectMode(requireHandle(), mode.native).toInt()

    fun setVolumeMode(mode: VolumeMode): Int = OH_AVPlayer_SetVolumeMode(requireHandle(), mode.native).toInt()

    fun setMediaMuted(type: MediaType, muted: Boolean): Int = OH_AVPlayer_SetMediaMuted(requireHandle(), type.native, muted).toInt()

    fun selectBitRate(bitRate: UInt): Int = OH_AVPlayer_SelectBitRate(requireHandle(), bitRate).toInt()

    fun setVideoSurface(window: HarmonyNativeWindow): Int = window.withNativeHandle {
        OH_AVPlayer_SetVideoSurface(requireHandle(), it.reinterpret()).toInt()
    }

    fun setVideoSideOutput(window: HarmonyNativeWindow): VideoOutput? = window.withNativeHandle {
        OH_AVPlayer_SetVideoSideOutput(requireHandle(), it.reinterpret())?.let { output ->
            outputGeneration++
            VideoOutput(this, outputGeneration, output)
        }
    }

    fun isPlaying(): Boolean = OH_AVPlayer_IsPlaying(requireHandle())

    fun isLooping(): Boolean = OH_AVPlayer_IsLooping(requireHandle())

    fun setLooping(loop: Boolean): Int = OH_AVPlayer_SetLooping(requireHandle(), loop).toInt()

    fun selectTrack(index: Int): Int = OH_AVPlayer_SelectTrack(requireHandle(), index).toInt()

    fun selectTrackWithMode(index: Int, mode: TrackSwitchMode): Int =
        OH_AVPlayer_SelectTrackWithMode(requireHandle(), index, mode.native).toInt()

    fun deselectTrack(index: Int): Int = OH_AVPlayer_DeselectTrack(requireHandle(), index).toInt()

    fun getCurrentTrack(trackType: Int): Int? = readInt { OH_AVPlayer_GetCurrentTrack(requireHandle(), trackType, it) }

    fun getTrackCount(): UInt = OH_AVPlayer_GetTrackCount(requireHandle())

    fun setLoudnessGain(gain: Float): Int = OH_AVPlayer_SetLoudnessGain(requireHandle(), gain).toInt()

    fun addFdSubtitleSource(fd: Int, offset: Long, size: Long): Int =
        OH_AVPlayer_AddFdSubtitleSource(requireHandle(), fd, offset, size).toInt()

    fun addUrlSubtitleSource(url: String): Int {
        require('\u0000' !in url)
        return OH_AVPlayer_AddUrlSubtitleSource(requireHandle(), url).toInt()
    }

    fun setPlaybackRange(start: Int, end: Int, closest: Boolean): Int =
        OH_AVPlayer_SetPlaybackRange(requireHandle(), start, end, closest).toInt()

    fun getPlaybackPosition(): Int = OH_AVPlayer_GetPlaybackPosition(requireHandle())

    fun isSeekContinuousSupported(): Boolean = OH_AVPlayer_IsSeekContinuousSupported(requireHandle())

    fun setTargetVideoWindowSize(width: Int, height: Int): Int =
        OH_AVPlayer_SetTargetVideoWindowSize(requireHandle(), width, height).toInt()

    fun setVideoSuperResolutionEnable(enabled: Boolean): Int =
        OH_AVPlayer_SetVideoSuperResolutionEnable(requireHandle(), enabled).toInt()

    fun setPlaybackStrategy(strategy: HarmonyAVPlaybackStrategy): Int =
        OH_AVPlayer_SetPlaybackStrategy(requireHandle(), strategy.requireHandle()).toInt()

    fun getMediaKeySystemInfo(): List<ProtectionSystemHeader>? = memScoped {
        val output = alloc<DRM_MediaKeySystemInfo>()
        if (OH_AVPlayer_GetMediaKeySystemInfo(requireHandle(), output.ptr).toInt() == Success) output.copyHeaders() else null
    }

    /** Keep the key session open until the player releases it. */
    fun setDecryptionConfig(session: HarmonyMediaKeySession, secureVideoPath: Boolean): Int =
        OH_AVPlayer_SetDecryptionConfig(requireHandle(), session.requireHandle(), secureVideoPath).toInt()

    fun setPlayerCallback(onInfo: (type: Int, extra: Int) -> Unit, onError: (code: Int, message: String?) -> Unit): Int {
        val player = requireHandle()
        val address = player.rawValue.toLong()
        legacyOwners.update { it + (address to this) }
        val previousInfo = legacyInfo.exchange(onInfo)
        val previousError = legacyError.exchange(onError)
        val callbacks = cValue<AVPlayerCallback> {
            this.onInfo = legacyInfoCallback
            this.onError = legacyErrorCallback
        }
        val status = OH_AVPlayer_SetPlayerCallback(player, callbacks).toInt()
        if (status != Success) {
            legacyInfo.store(previousInfo)
            legacyError.store(previousError)
        }
        return status
    }

    fun setMediaKeySystemInfoCallback(callback: (List<ProtectionSystemHeader>) -> Unit): Int {
        val player = requireHandle()
        legacyOwners.update { it + (player.rawValue.toLong() to this) }
        val previous = keySystemInfo.exchange(callback)
        val status = OH_AVPlayer_SetMediaKeySystemInfoCallback(player, keySystemInfoCallback).toInt()
        if (status != Success) keySystemInfo.store(previous)
        return status
    }

    /** The format is borrowed during the callback. Use [HarmonyAVFormat.copy] to retain it. */
    fun setOnInfoCallback(callback: ((type: Int, format: HarmonyAVFormat?) -> Unit)?): Int = register(info, callback) {
        OH_AVPlayer_SetOnInfoCallback(requireHandle(), if (callback == null) null else infoCallback, context).toInt()
    }

    fun setAmplitudeUpdateCallback(callback: ((DoubleArray) -> Unit)?): Int = register(amplitude, callback) {
        OH_AVPlayer_SetAmplitudeUpdateCallback(requireHandle(), if (callback == null) null else amplitudeCallback, context).toInt()
    }

    /** The formats are borrowed during the callback. Use [HarmonyAVFormat.copy] to retain them. */
    fun setSeiReceivedCallback(payloadTypes: IntArray, callback: ((List<HarmonyAVFormat?>, position: Int) -> Unit)?): Int = memScoped {
        val types = if (payloadTypes.isEmpty()) null else allocArray<IntVar>(payloadTypes.size) { index -> value = payloadTypes[index] }
        register(sei, callback) {
            OH_AVPlayer_SetSeiReceivedCallback(requireHandle(), types, payloadTypes.size.toUInt(), if (callback == null) null else seiCallback, context).toInt()
        }
    }

    fun setPCMOutputCallback(callback: ((HarmonyAVBuffer) -> Unit)?): Int = register(pcmOutput, callback) {
        OH_AVPlayer_SetPCMOutputCallback(requireHandle(), if (callback == null) null else pcmOutputCallback, context).toInt()
    }

    fun setPCMProcessorCallback(callback: ((HarmonyAVBuffer) -> Unit)?): Int = register(pcmProcessor, callback) {
        OH_AVPlayer_SetPCMProcessorCallback(requireHandle(), if (callback == null) null else pcmProcessorCallback, context).toInt()
    }

    fun setPCMProcessorMaxLen(maxLength: Int): Int = OH_AVPlayer_SetPCMProcessorMaxLen(requireHandle(), maxLength).toInt()

    fun setOnErrorCallback(callback: (code: Int, message: String?) -> Unit): Int {
        val current = requireHandle()
        val previous = errorCallbacks.load()[token]
        errorCallbacks.update { it + (token to callback) }
        val status = OH_AVPlayer_SetOnErrorCallback(current, errorCallback, token.toCPointer<CPointed>()).toInt()
        if (status != Success) errorCallbacks.update { if (previous == null) it - token else it + (token to previous) }
        return status
    }

    /** The address is borrowed. The receiving native API must respect the player's lifetime. */
    fun <T> withNativeAddress(block: (Long) -> T): T = block(requireHandle().rawValue.toLong())

    private fun requireHandle(): HarmonyAVPlayerHandle = checkNotNull(handle) { "The AVPlayer is released" }

    private val context: COpaquePointer? get() = token.toCPointer()

    private fun <T> register(slot: AtomicReference<T?>, callback: T?, register: () -> Int): Int {
        requireHandle()
        callbackOwners.update { it + (token to this) }
        val previous = slot.exchange(callback)
        val status = register()
        if (status != Success) slot.store(previous)
        return status
    }

    private fun clearDataSource() {
        readData.store(null)
        dataSource?.let { nativeHeap.free(it) }
        dataSource = null
    }

    private fun release(release: (HarmonyAVPlayerHandle) -> OH_AVErrCode): Int {
        val current = handle ?: return Success
        val status = release(current).toInt()
        if (status == Success) {
            handle = null
            clearDataSource()
            callbackOwners.update { it - token }
            legacyOwners.update { it - current.rawValue.toLong() }
            errorCallbacks.update { it - token }
        }
        return status
    }

    private inline fun readInt(read: (CPointer<IntVar>) -> OH_AVErrCode): Int? = memScoped {
        val output = alloc<IntVar>()
        if (read(output.ptr).toInt() == Success) output.value else null
    }

    companion object {
        val Success: Int get() = AV_ERR_OK.toInt()

        fun create(): HarmonyAVPlayer? = OH_AVPlayer_Create()?.let(::HarmonyAVPlayer)

        private val nextToken = AtomicLong(1)
        private val errorCallbacks = AtomicReference<Map<Long, (Int, String?) -> Unit>>(emptyMap())
        private val callbackOwners = AtomicReference<Map<Long, HarmonyAVPlayer>>(emptyMap())
        private val legacyOwners = AtomicReference<Map<Long, HarmonyAVPlayer>>(emptyMap())

        private fun callbackOwner(context: COpaquePointer?): HarmonyAVPlayer? =
            context?.rawValue?.toLong()?.let { callbackOwners.load()[it] }

        private fun legacyOwner(player: HarmonyAVPlayerHandle?): HarmonyAVPlayer? =
            player?.rawValue?.toLong()?.let { legacyOwners.load()[it] }

        private inline fun dispatch(block: () -> Unit) {
            try { block() }
            catch (failure: Throwable) { HarmonyLog.error("HarmonyAVPlayer", failure.stackTraceToString()) }
        }

        private val readAtCallback = staticCFunction { buffer: CPointer<HarmonyAVBufferType>?, length: Int, position: Long, context: COpaquePointer? ->
            val read = callbackOwner(context)?.readData?.load()
            if (buffer == null || read == null || length < 0) -1
            else {
                val borrowed = HarmonyAVBuffer(buffer, writable = true)
                try {
                    val destination = ByteArray(length.coerceAtMost(borrowed.capacity))
                    val result = read(position, destination)
                    if (result > 0) borrowed.write(destination, size = result)
                    result
                }
                catch (failure: Throwable) {
                    HarmonyLog.error("HarmonyAVPlayer", failure.stackTraceToString())
                    -1
                }
                finally { borrowed.invalidate() }
            }
        }

        private val legacyInfoCallback = staticCFunction { player: HarmonyAVPlayerHandle?, type: AVPlayerOnInfoType, extra: Int ->
            dispatch { legacyOwner(player)?.legacyInfo?.load()?.invoke(type.toInt(), extra) }
        }

        private val legacyErrorCallback = staticCFunction { player: HarmonyAVPlayerHandle?, code: Int, message: CPointer<ByteVar>? ->
            dispatch { legacyOwner(player)?.legacyError?.load()?.invoke(code, message?.toKString()) }
        }

        private val keySystemInfoCallback = staticCFunction { player: HarmonyAVPlayerHandle?, info: CPointer<DRM_MediaKeySystemInfo>? ->
            dispatch {
                val callback = legacyOwner(player)?.keySystemInfo?.load()
                if (info != null && callback != null) callback(info.pointed.copyHeaders())
            }
        }

        private val infoCallback = staticCFunction { _: HarmonyAVPlayerHandle?, type: AVPlayerOnInfoType, format: CPointer<HarmonyAVFormatType>?, context: COpaquePointer? ->
            dispatch {
                val callback = callbackOwner(context)?.info?.load()
                if (callback != null) format?.let { HarmonyAVFormat(it, owned = false) }.use { callback(type.toInt(), it) }
            }
        }

        private val amplitudeCallback = staticCFunction { _: HarmonyAVPlayerHandle?, values: CPointer<DoubleVar>?, size: UInt, context: COpaquePointer? ->
            dispatch {
                val callback = callbackOwner(context)?.amplitude?.load()
                if (callback != null && size <= Int.MAX_VALUE.toUInt()) {
                    if (values != null) callback(DoubleArray(size.toInt()) { values[it] })
                    else if (size == 0u) callback([])
                }
            }
        }

        private val seiCallback = staticCFunction { _: HarmonyAVPlayerHandle?, message: CPointer<HarmonyAVSeiMessageArrayType>?, position: Int, context: COpaquePointer? ->
            dispatch {
                val callback = callbackOwner(context)?.sei?.load()
                if (callback != null && message != null) {
                    val count = OH_AVSeiMessage_GetSeiCount(message)
                    check(count <= Int.MAX_VALUE.toUInt())
                    val formats = List(count.toInt()) { index ->
                        OH_AVSeiMessage_GetSei(message, index.toUInt())?.let { HarmonyAVFormat(it) }
                    }
                    try { callback(formats, position) }
                    finally { formats.forEach { it?.close() } }
                }
            }
        }

        private val pcmOutputCallback = staticCFunction { _: HarmonyAVPlayerHandle?, buffer: CPointer<HarmonyAVBufferType>?, context: COpaquePointer? ->
            dispatch { dispatchPcm(buffer, writable = false, callbackOwner(context)?.pcmOutput?.load()) }
        }

        private val pcmProcessorCallback = staticCFunction { _: HarmonyAVPlayerHandle?, buffer: CPointer<HarmonyAVBufferType>?, context: COpaquePointer? ->
            dispatch { dispatchPcm(buffer, writable = true, callbackOwner(context)?.pcmProcessor?.load()) }
        }

        private fun dispatchPcm(buffer: CPointer<HarmonyAVBufferType>?, writable: Boolean, callback: ((HarmonyAVBuffer) -> Unit)?) {
            if (buffer == null || callback == null) return
            val borrowed = HarmonyAVBuffer(buffer, writable)
            try { callback(borrowed) }
            finally { borrowed.invalidate() }
        }

        private val errorCallback = staticCFunction { _: HarmonyAVPlayerHandle?, code: Int, message: CPointer<ByteVar>?, data: COpaquePointer? ->
            val callback = data?.rawValue?.toLong()?.let { errorCallbacks.load()[it] }
            if (callback != null) {
                try { callback(code, message?.toKString()) }
                catch (failure: Throwable) { HarmonyLog.error("HarmonyAVPlayer", failure.stackTraceToString()) }
            }
        }
    }
}

private fun DRM_MediaKeySystemInfo.copyHeaders(): List<HarmonyAVPlayer.ProtectionSystemHeader> {
    check(psshCount <= MAX_PSSH_INFO_COUNT.toUInt())
    return List(psshCount.toInt()) { index ->
        val entry = psshInfo[index]
        check(entry.dataLen in 0 .. MAX_PSSH_DATA_LEN)
        HarmonyAVPlayer.ProtectionSystemHeader(entry.uuid.readBytes(DRM_UUID_LEN), entry.data.readBytes(entry.dataLen))
    }
}
