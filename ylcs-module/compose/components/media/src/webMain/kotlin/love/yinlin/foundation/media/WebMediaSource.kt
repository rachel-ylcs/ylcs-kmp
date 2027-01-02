@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.foundation.media

import kotlinx.coroutines.await
import kotlinx.io.readByteArray
import love.yinlin.exception.catchingNull
import love.yinlin.foundation.fs.File
import love.yinlin.foundation.fs.browserSnapshot
import love.yinlin.web.binary.binaryBlob
import love.yinlin.web.binary.readArrayBuffer
import love.yinlin.web.member
import love.yinlin.web.stringOrNull
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.toInt8Array
import org.w3c.dom.HTMLMediaElement
import org.w3c.dom.url.URL
import org.w3c.files.Blob

private val mediaScheme = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
internal fun mediaErrorMessage(element: HTMLMediaElement): String? = element.error?.member("message")?.stringOrNull()?.takeIf { it.isNotEmpty() }

internal suspend fun File.readWebMediaBuffer(): ArrayBuffer = browserSnapshot()?.readArrayBuffer()?.await() ?: read { it.readByteArray().toInt8Array().buffer }

internal fun HTMLMediaElement.clearWebMedia() {
    pause()
    removeAttribute("src")
    load()
}

internal fun Double.mediaMilliseconds(): Long = if (isFinite()) (this * 1000).toLong().coerceAtLeast(0L) else 0L

internal class WebMediaSource private constructor(val url: String, private val owned: Boolean) {
    companion {
        private fun fromBlob(blob: Blob) = WebMediaSource(URL.createObjectURL(blob), true)

        suspend fun fromFile(file: File): WebMediaSource = fromBlob(file.browserSnapshot() ?: binaryBlob(file.read { it.readByteArray().toInt8Array().buffer }))

        suspend fun resolve(path: String): WebMediaSource {
            require(path.isNotBlank()) { "Media source is empty" }

            val snapshot = if (mediaScheme.containsMatchIn(path) || path.startsWith("//")) null else catchingNull { File(path).browserSnapshot() }
            return if (snapshot == null) WebMediaSource(path, false) else fromBlob(snapshot)
        }
    }

    fun release() {
        if (owned) URL.revokeObjectURL(url)
    }
}
