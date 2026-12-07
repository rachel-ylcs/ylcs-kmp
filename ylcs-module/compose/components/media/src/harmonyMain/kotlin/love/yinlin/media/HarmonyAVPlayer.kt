@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.media

import kotlinx.cinterop.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import love.yinlin.concurrent.Atomic
import love.yinlin.concurrent.Lock
import love.yinlin.concurrent.atomic
import love.yinlin.extension.cleaning
import love.yinlin.uri.Uri
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.harmony.media.*
import platform.harmony.posix.O_CLOEXEC
import platform.harmony.posix.O_RDONLY
import platform.harmony.posix.SEEK_END
import platform.harmony.posix.SEEK_SET
import platform.harmony.posix.close
import platform.harmony.posix.lseek
import platform.harmony.posix.open
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal class HarmonyAVPlayer(
    private val usage: OH_AudioStream_Usage,
    private val mixWithOtherAudio: Boolean = true,
) : AutoCloseable {
    private val player = checkNotNull(OH_AVPlayer_Create()) { "无法创建鸿蒙 AVPlayer" }
    private var descriptor = -1
    private val frameLock = Lock()
    private var image: HarmonyNativeImageHandle? = null
    private var closed = false
    private val failure = atomic<String?>(null)
    private val frames = Channel<Unit>(Channel.CONFLATED)
    val videoFrames: ReceiveChannel<Unit> get() = frames
    private val token = callbacksLock.synchronized {
        (++nextPlayerToken).also { playerCallbacks[it] = HarmonyPlayerCallbacks(failure, frames) }
    }

    init {
        try {
            checkMedia(OH_AVPlayer_SetOnErrorCallback(player, avErrorCallback, token.toCPointer<ByteVar>()), "注册播放回调")
        }
        catch (error: Throwable) {
            close()
            throw error
        }
    }

    suspend fun prepare(path: String, video: Boolean = false, loop: Boolean = false, localFile: Boolean = false) {
        checkOpen()
        require(path.isNotBlank() && '\u0000' !in path) { "无效的媒体地址" }
        if (!localFile && (path.startsWith("http://", ignoreCase = true) || path.startsWith("https://", ignoreCase = true))) {
            checkMedia(OH_AVPlayer_SetURLSource(player, path), "打开网络媒体")
        }
        else {
            val file = if (localFile) path else when {
                path.startsWith("file:///", ignoreCase = true) -> Uri.decodeUri(path.substring(7))
                path.startsWith("file://localhost/", ignoreCase = true) -> Uri.decodeUri(path.substring(16))
                "://" in path -> throw IOException("不支持的媒体地址：$path")
                else -> path
            }
            descriptor = open(file, O_RDONLY or O_CLOEXEC)
            check(descriptor >= 0) { "无法打开媒体文件：$file" }
            val size = lseek(descriptor, 0L, SEEK_END)
            require(size > 0L) { "媒体文件为空或无法读取：$file" }
            check(lseek(descriptor, 0L, SEEK_SET) == 0L) { "无法读取媒体文件起始位置：$file" }
            checkMedia(OH_AVPlayer_SetFDSource(player, descriptor, 0L, size), "设置本地媒体")
        }

        checkMedia(OH_AVPlayer_SetAudioRendererInfo(player, usage), "设置音频类型")
        checkMedia(OH_AVPlayer_SetAudioInterruptMode(player,
            if (mixWithOtherAudio) AUDIOSTREAM_INTERRUPT_MODE_SHARE else AUDIOSTREAM_INTERRUPT_MODE_INDEPENDENT), "设置音频焦点")
        if (video) {
            image = checkNotNull(rachel_harmony_video_create(player, frameAvailableCallback, token.toCPointer<ByteVar>())) {
                "无法创建鸿蒙视频缓冲区"
            }
        }

        checkMedia(OH_AVPlayer_Prepare(player), "准备媒体")
        val prepared = withTimeoutOrNull(30.seconds) {
            while (state() != AV_PREPARED) delay(20.milliseconds)
            true
        } ?: false
        if (!prepared) throw IOException("等待鸿蒙 AVPlayer 准备媒体超时")
        if (loop && duration() > 0L) OH_AVPlayer_SetLooping(player, true)
    }

    fun state(): AVPlayerState = memScoped {
        checkOpen()
        failure.value?.let { throw IOException(it) }
        val state = alloc<AVPlayerStateVar>()
        checkMedia(OH_AVPlayer_GetState(player, state.ptr), "读取播放状态")
        check(state.value != AV_ERROR) { failure.value ?: "鸿蒙 AVPlayer 播放失败" }
        state.value
    }

    fun position(): Long = memScoped {
        val value = alloc<IntVar>()
        if (OH_AVPlayer_GetCurrentTime(player, value.ptr) == AV_ERR_OK) value.value.toLong().coerceAtLeast(0L) else 0L
    }

    fun duration(): Long = memScoped {
        val value = alloc<IntVar>()
        if (OH_AVPlayer_GetDuration(player, value.ptr) == AV_ERR_OK) value.value.toLong().coerceAtLeast(0L) else 0L
    }

    fun play() = checkMedia(OH_AVPlayer_Play(player), "播放媒体")
    fun pause() = checkMedia(OH_AVPlayer_Pause(player), "暂停媒体")

    fun seek(position: Long) {
        val maximum = duration().takeIf { it > 0L } ?: Int.MAX_VALUE.toLong()
        val target = position.coerceIn(0L, maximum).toInt()
        checkMedia(OH_AVPlayer_Seek(player, target, AV_SEEK_CLOSEST), "调整播放进度")
    }

    fun videoFrame(): Image? = frameLock.synchronized {
        val consumer = image ?: return@synchronized null
        memScoped {
            val frame = alloc<RachelHarmonyVideoFrame>()
            val acquired = rachel_harmony_video_acquire(consumer, frame.ptr)
            if (acquired == 0) return@memScoped null
            check(acquired > 0) { "无法读取鸿蒙视频缓冲区" }
            cleaning({
                val stride = frame.width * 4
                val data = Data.makeUninitialized(stride * frame.height)
                cleaning({
                    val pixels = checkNotNull(interpretCPointer<UByteVar>(data.writableData()))
                    check(rachel_harmony_video_copy(frame.ptr, pixels)) { "鸿蒙视频缓冲区格式不受支持：${frame.format}" }
                    Image.makeRaster(ImageInfo(frame.width, frame.height, ColorType.RGBA_8888, ColorAlphaType.OPAQUE), data, stride)
                }, data::close)
            }) { rachel_harmony_video_release(consumer, frame.ptr) }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        callbacksLock.synchronized { playerCallbacks.remove(token) }
        frames.close()
        OH_AVPlayer_ReleaseSync(player)
        if (descriptor >= 0) {
            close(descriptor)
            descriptor = -1
        }
        frameLock.synchronized {
            image?.let(::rachel_harmony_video_destroy)
            image = null
        }
    }

    private fun checkMedia(result: OH_AVErrCode, operation: String) {
        if (result != AV_ERR_OK) throw IOException("$operation 失败：${failure.value ?: result}")
    }

    private fun checkOpen() {
        if (closed) throw CancellationException("鸿蒙媒体已被卸载")
    }
}

private class HarmonyPlayerCallbacks(val error: Atomic<String?>, val frames: Channel<Unit>)

private val callbacksLock = Lock()
private val playerCallbacks = mutableMapOf<Long, HarmonyPlayerCallbacks>()
private var nextPlayerToken = 0L

private val avErrorCallback = staticCFunction {
        _: HarmonyAVPlayerHandle?, code: Int, message: CPointer<ByteVar>?, data: COpaquePointer? ->
    val target = callbacksLock.synchronized { playerCallbacks[data.rawValue.toLong()]?.error }
    if (target != null) target.value = "AVPlayer $code: ${message?.toKString().orEmpty()}"
    Unit
}

private val frameAvailableCallback = staticCFunction { data: COpaquePointer? ->
    val target = callbacksLock.synchronized { playerCallbacks[data.rawValue.toLong()]?.frames }
    target?.trySend(Unit)
    Unit
}
