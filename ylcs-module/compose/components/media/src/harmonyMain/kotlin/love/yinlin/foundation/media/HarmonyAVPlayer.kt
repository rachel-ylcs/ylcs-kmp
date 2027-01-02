@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.media

import kotlinx.cinterop.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.io.IOException
import androidx.compose.ui.unit.IntSize
import love.yinlin.concurrent.Lock
import love.yinlin.concurrent.atomic
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import love.yinlin.platform.harmony.core.HarmonyAVPlayer as NativeAVPlayer
import love.yinlin.platform.harmony.core.HarmonyAVPlayer.AudioUsage
import love.yinlin.platform.harmony.core.HarmonyAVPlayer.InterruptMode
import love.yinlin.platform.harmony.core.HarmonyAVPlayer.SeekMode
import love.yinlin.platform.harmony.core.HarmonyAVPlayer.State
import love.yinlin.uri.Uri
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.harmony.media.*
import platform.harmony.posix.*
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal class HarmonyAVPlayer(
    private val usage: AudioUsage,
    private val mixWithOtherAudio: Boolean = true,
) : AutoCloseable {
    private val player = checkNotNull(NativeAVPlayer.create())
    private var descriptor = -1
    private val frameLock = Lock()
    private var image: HarmonyNativeImageHandle? = null
    private var closed = false
    private val failure = atomic<String?>(null)
    private val observedState = atomic<State?>(null)
    private val observedDuration = atomic(0L)
    private val seekPosition = atomic<Long?>(null)
    private val seeking = atomic(false)
    private val stateChanges = Channel<Unit>(Channel.CONFLATED)
    val videoFrames: ReceiveChannel<Unit> field = Channel<Unit>(Channel.CONFLATED)

    private val token = callbacksLock.synchronized {
        (++nextPlayerToken).also { frameCallbacks[it] = videoFrames }
    }

    init {
        throwClean({
            checkMedia(player.setOnInfoCallback { type, format ->
                when (type) {
                    AV_INFO_TYPE_STATE_CHANGE.toInt() -> {
                        val stateKey = OH_PLAYER_STATE?.toKString()
                        observedState.value = if (stateKey != null) format?.getInt(stateKey)?.let(::resolveState) else null
                        stateChanges.trySend(Unit)
                    }
                    AV_INFO_TYPE_SEEKDONE.toInt() -> {
                        val seekKey = OH_PLAYER_SEEK_POSITION?.toKString()
                        val target = if (seekKey != null) format?.getInt(seekKey)?.toLong()?.coerceAtLeast(0L) else null
                        if (target != null) seekPosition.value = target
                        seeking.value = false
                    }
                    AV_INFO_TYPE_POSITION_UPDATE.toInt() -> {
                        if (!seeking.value && observedState.value == State.Playing) seekPosition.value = null
                    }
                    AV_INFO_TYPE_DURATION_UPDATE.toInt() -> {
                        val durationKey = OH_PLAYER_DURATION?.toKString()
                        val total = if (durationKey != null) format?.getLong(durationKey)?.coerceAtLeast(0L) else null
                        if (total != null && total > 0L) observedDuration.value = total
                    }
                }
            }, "注册播放信息回调")
            checkMedia(player.setOnErrorCallback { code, message ->
                failure.value = "AVPlayer $code: ${message.orEmpty()}"
                stateChanges.trySend(Unit)
            }, "注册播放回调")
        }, ::close)
    }

    suspend fun prepare(path: String, video: Boolean = false, loop: Boolean = false, localFile: Boolean = false) {
        checkOpen()
        require(path.isNotBlank() && '\u0000' !in path) { "无效的媒体地址" }
        if (!localFile && (path.startsWith("http://", ignoreCase = true) || path.startsWith("https://", ignoreCase = true))) {
            checkMedia(player.setURLSource(path), "打开网络媒体")
        }
        else {
            val file = if (localFile) path else resolveHarmonyLocalPath(path) ?: throw IOException("不支持的媒体地址：$path")
            descriptor = open(file, O_RDONLY or O_CLOEXEC)
            check(descriptor >= 0) { "无法打开媒体文件：$file" }
            val size = lseek(descriptor, 0L, SEEK_END)
            require(size > 0L) { "媒体文件为空或无法读取：$file" }
            check(lseek(descriptor, 0L, SEEK_SET) == 0L) { "无法读取媒体文件起始位置：$file" }
            checkMedia(player.setFDSource(descriptor, 0L, size), "设置本地媒体")
        }

        awaitState(State.Initialized, "等待 AVPlayer 初始化媒体超时")

        checkMedia(player.setAudioRendererInfo(usage), "设置音频类型")
        checkMedia(player.setAudioInterruptMode(if (mixWithOtherAudio) InterruptMode.Share else InterruptMode.Independent), "设置音频焦点")
        if (video) {
            image = player.withNativeAddress { address ->
                checkNotNull(rachel_harmony_video_create(address.toCPointer(), frameAvailableCallback, token.toCPointer<ByteVar>())) { "无法创建视频缓冲区" }
            }
        }

        checkMedia(player.prepare(), "准备媒体")

        awaitState(State.Prepared, "等待 AVPlayer 准备媒体超时")
        if (loop && duration() > 0L) player.setLooping(true)
    }

    fun state(): State {
        checkOpen()
        failure.value?.let { throw IOException(it) }
        val state = observedState.value ?: run {
            val result = player.getState()
            checkMedia(result.status, "读取播放状态")
            checkNotNull(result.state) { "无法识别 AVPlayer 播放状态" }
        }
        check(state != State.Error) { failure.value ?: "AVPlayer 播放失败" }
        return state
    }

    fun position(): Long {
        val pending = seekPosition.value
        val current = player.getCurrentTime()?.toLong()?.coerceAtLeast(0L) ?: 0L
        if (pending != null) {
            if (observedState.value == State.Playing && !seeking.value && (current > 0L || pending == 0L)) {
                seekPosition.value = null
                return current
            }
            return pending
        }
        return current
    }

    fun duration(): Long {
        val cached = observedDuration.value
        if (cached > 0L) return cached
        val current = player.getDuration()?.toLong()?.coerceAtLeast(0L) ?: 0L
        if (current > 0L) observedDuration.value = current
        return current
    }

    fun play() = checkMedia(player.play(), "播放媒体")
    fun pause() = checkMedia(player.pause(), "暂停媒体")
    fun mute() = checkMedia(player.setVolume(0f, 0f), "关闭视频声音")
    fun videoSize(): IntSize = IntSize(player.getVideoWidth() ?: 0, player.getVideoHeight() ?: 0)

    fun seek(position: Long) {
        val maximum = duration().takeIf { it > 0L } ?: Int.MAX_VALUE.toLong()
        val target = position.coerceIn(0L, maximum).toInt()
        seeking.value = true
        seekPosition.value = target.toLong()
        checkMedia(player.seek(target, SeekMode.Closest), "调整播放进度")
    }

    fun videoFrame(): Image? = frameLock.synchronized {
        val consumer = image ?: return@synchronized null
        memScoped {
            val frame = alloc<RachelHarmonyVideoFrame>()
            val acquired = rachel_harmony_video_acquire(consumer, frame.ptr)
            if (acquired == 0) return@memScoped null
            check(acquired > 0) { "无法读取视频缓冲区" }
            cleaning({
                val stride = frame.width * 4
                val data = Data.makeUninitialized(stride * frame.height)
                cleaning({
                    val pixels = checkNotNull(interpretCPointer<UByteVar>(data.writableData()))
                    check(rachel_harmony_video_copy(frame.ptr, pixels)) { "视频缓冲区格式不受支持：${frame.format}" }
                    Image.makeRaster(ImageInfo(frame.width, frame.height, ColorType.RGBA_8888, ColorAlphaType.OPAQUE), data, stride)
                }, data::close)
            }) { rachel_harmony_video_release(consumer, frame.ptr) }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        callbacksLock.synchronized { frameCallbacks.remove(token) }
        stateChanges.close()
        videoFrames.close()
        player.releaseSync()
        if (descriptor >= 0) {
            close(descriptor)
            descriptor = -1
        }
        frameLock.synchronized {
            image?.let(::rachel_harmony_video_destroy)
            image = null
        }
    }

    private suspend fun awaitState(target: State, timeoutMessage: String) {
        val reached = Coroutines.timeoutOrNull(30.seconds) {
            while (state() != target) {
                Coroutines.timeoutOrNull(20.milliseconds) { stateChanges.receiveCatching() }
            }
            true
        } ?: false
        if (!reached) throw IOException(timeoutMessage)
    }

    private fun resolveState(code: Int): State? = when (code) {
        AV_IDLE.toInt() -> State.Idle
        AV_INITIALIZED.toInt() -> State.Initialized
        AV_PREPARED.toInt() -> State.Prepared
        AV_PLAYING.toInt() -> State.Playing
        AV_PAUSED.toInt() -> State.Paused
        AV_STOPPED.toInt() -> State.Stopped
        AV_COMPLETED.toInt() -> State.Completed
        AV_RELEASED.toInt() -> State.Released
        AV_ERROR.toInt() -> State.Error
        else -> null
    }

    private fun checkMedia(result: Int, operation: String) {
        if (result != NativeAVPlayer.Success) throw IOException("$operation 失败：${failure.value ?: result}")
    }

    private fun checkOpen() {
        if (closed) throw CancellationException("媒体已被卸载")
    }
}

internal fun resolveHarmonyLocalPath(uri: String): String? = when {
    uri.startsWith("file:///", ignoreCase = true) -> Uri.decodeUri(uri.substring(7))
    uri.startsWith("file://localhost/", ignoreCase = true) -> Uri.decodeUri(uri.substring(16))
    "://" in uri -> null
    else -> uri
}

private val callbacksLock = Lock()
private val frameCallbacks = mutableMapOf<Long, Channel<Unit>>()
private var nextPlayerToken = 0L

private val frameAvailableCallback = staticCFunction { data: COpaquePointer? ->
    val target = callbacksLock.synchronized { frameCallbacks[data.rawValue.toLong()] }
    target?.trySend(Unit)
    Unit
}
