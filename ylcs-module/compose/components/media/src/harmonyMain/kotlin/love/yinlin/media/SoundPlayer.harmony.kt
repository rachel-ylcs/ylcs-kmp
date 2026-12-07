@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.media

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import love.yinlin.coroutines.Coroutines
import love.yinlin.extension.catchingNull
import love.yinlin.foundation.PlatformContext
import love.yinlin.fs.File
import platform.harmony.media.*
import kotlin.uuid.Uuid

actual class SoundPlayer actual constructor() {
    private var sounds: List<HarmonyAVPlayer> = []
    private val pending = mutableSetOf<HarmonyAVPlayer>()
    private var generation = 0L
    private var closed = false

    actual suspend fun loadFromByteArray(data: List<ByteArray>) = replace(data) { bytes ->
        require(bytes.isNotEmpty()) { "音效数据为空" }
        val file = File("${PlatformContext.Instance.cacheDir}/rachel-sound-${Uuid.generateV7()}")
        try {
            check(file.writeByteArray(bytes)) { "无法保存音效数据" }
            prepare(file.path, localFile = true)
        }
        finally {
            withContext(NonCancellable) { catchingNull { file.delete() } }
        }
    }

    actual suspend fun loadFromPath(data: List<File>) = replace(data) { file -> prepare(file.path, localFile = true) }

    private suspend fun <T> replace(items: List<T>, load: suspend HarmonyAVPlayer.(T) -> Unit) = Coroutines.mainImmediate {
        if (closed) return@mainImmediate
        val request = ++generation
        pending.forEach(HarmonyAVPlayer::close)
        pending.clear()
        val staged: MutableList<HarmonyAVPlayer> = []
        var retained = false

        try {
            for (item in items) {
                checkRequest(request)
                val player = HarmonyAVPlayer(AUDIOSTREAM_USAGE_GAME)
                pending += player
                staged += player
                player.load(item)
            }
            checkRequest(request)
            val previous = sounds
            sounds = staged
            retained = true
            previous.forEach(HarmonyAVPlayer::close)
        }
        finally {
            pending.removeAll(staged)
            if (!retained) staged.forEach(HarmonyAVPlayer::close)
        }
    }

    private suspend fun checkRequest(request: Long) {
        currentCoroutineContext().ensureActive()
        if (closed || request != generation) throw CancellationException("音效加载已被替换")
    }

    actual fun play(index: Int) = Coroutines.dispatchUI {
        val sound = sounds.getOrNull(index)
        if (!closed && sound != null) {
            catchingNull {
                when (sound.state()) {
                    AV_PLAYING -> sound.seek(0L)
                    AV_PAUSED -> {
                        sound.seek(0L)
                        sound.play()
                    }
                    AV_PREPARED, AV_COMPLETED -> sound.play()
                    else -> Unit
                }
            }
        }
    }

    actual fun release() = Coroutines.dispatchUI {
        if (!closed) {
            closed = true
            generation++
            pending.forEach(HarmonyAVPlayer::close)
            pending.clear()
            sounds.forEach(HarmonyAVPlayer::close)
            sounds = []
        }
    }
}
