@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.foundation.media

import kotlinx.coroutines.await
import love.yinlin.exception.catching
import love.yinlin.foundation.fs.File
import love.yinlin.web.browser.createAudioContext
import love.yinlin.web.browser.playBuffer
import love.yinlin.web.observeRejection
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.toInt8Array
import org.w3c.audio.AudioBuffer
import org.w3c.audio.AudioContext

actual class SoundPlayer {
    private var caches: List<AudioBuffer> = []
    private var context: AudioContext? = null
    private var revision = 0L
    private var released = false

    private suspend fun load(count: Int, read: suspend (Int) -> ArrayBuffer) {
        if (released) return

        val request = ++revision
        catching {
            val decoded = ArrayList<AudioBuffer>(count)
            if (count > 0) {
                val active = context ?: createAudioContext().also { context = it }
                for (index in 0 ..< count) {
                    val bytes = read(index)
                    if (request != revision) return@catching
                    decoded += active.decodeAudioData(bytes).await()
                    if (request != revision) return@catching
                }
            }
            caches = decoded
        }
    }

    actual suspend fun loadFromByteArray(data: List<ByteArray>) = load(data.size) { data[it].toInt8Array().buffer }

    actual suspend fun loadFromPath(data: List<File>) = load(data.size) { data[it].readWebMediaBuffer() }

    actual fun play(index: Int) {
        val active = context ?: return
        val buffer = caches.getOrNull(index) ?: return
        val _ = active.playBuffer(buffer).observeRejection()
    }

    actual fun release() {
        released = true
        revision++
        caches = []
        val active = context ?: return
        context = null
        val _ = active.close().observeRejection()
    }
}
