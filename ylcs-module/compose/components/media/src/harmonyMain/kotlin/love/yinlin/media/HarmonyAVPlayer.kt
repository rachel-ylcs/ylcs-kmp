@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.media

import kotlinx.cinterop.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import love.yinlin.concurrent.Lock
import love.yinlin.concurrent.atomic
import love.yinlin.extension.cleaning
import love.yinlin.extension.throwClean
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
    val videoFrames: ReceiveChannel<Unit> field = Channel<Unit>(Channel.CONFLATED)

    private val token = callbacksLock.synchronized {
        (++nextPlayerToken).also { frameCallbacks[it] = videoFrames }
    }

    init {
        throwClean({
            checkMedia(player.setOnErrorCallback { code, message ->
                failure.value = "AVPlayer $code: ${message.orEmpty()}"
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
            checkMedia(player.setFDSource(descriptor, 0L, size), "设置本地媒体")
        }

        checkMedia(player.setAudioRendererInfo(usage), "设置音频类型")
        checkMedia(player.setAudioInterruptMode(if (mixWithOtherAudio) InterruptMode.Share else InterruptMode.Independent), "设置音频焦点")
        if (video) {
            image = player.withNativeAddress { address ->
                checkNotNull(rachel_harmony_video_create(address.toCPointer(), frameAvailableCallback, token.toCPointer<ByteVar>())) { "无法创建视频缓冲区" }
            }
        }

        checkMedia(player.prepare(), "准备媒体")

        val prepared = withTimeoutOrNull(30.seconds) {
            while (state() != State.Prepared) delay(20.milliseconds)
            true
        } ?: false

        if (!prepared) throw IOException("等待 AVPlayer 准备媒体超时")
        if (loop && duration() > 0L) player.setLooping(true)
    }

    fun state(): State {
        checkOpen()
        failure.value?.let { throw IOException(it) }
        val result = player.getState()
        checkMedia(result.status, "读取播放状态")
        val state = checkNotNull(result.state) { "无法识别 AVPlayer 播放状态" }
        check(state != State.Error) { failure.value ?: "AVPlayer 播放失败" }
        return state
    }

    fun position(): Long = player.getCurrentTime()?.toLong()?.coerceAtLeast(0L) ?: 0L

    fun duration(): Long = player.getDuration()?.toLong()?.coerceAtLeast(0L) ?: 0L

    fun play() = checkMedia(player.play(), "播放媒体")
    fun pause() = checkMedia(player.pause(), "暂停媒体")

    fun seek(position: Long) {
        val maximum = duration().takeIf { it > 0L } ?: Int.MAX_VALUE.toLong()
        val target = position.coerceIn(0L, maximum).toInt()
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

    private fun checkMedia(result: Int, operation: String) {
        if (result != NativeAVPlayer.Success) throw IOException("$operation 失败：${failure.value ?: result}")
    }

    private fun checkOpen() {
        if (closed) throw CancellationException("媒体已被卸载")
    }
}

private val callbacksLock = Lock()
private val frameCallbacks = mutableMapOf<Long, Channel<Unit>>()
private var nextPlayerToken = 0L

private val frameAvailableCallback = staticCFunction { data: COpaquePointer? ->
    val target = callbacksLock.synchronized { frameCallbacks[data.rawValue.toLong()] }
    target?.trySend(Unit)
    Unit
}
