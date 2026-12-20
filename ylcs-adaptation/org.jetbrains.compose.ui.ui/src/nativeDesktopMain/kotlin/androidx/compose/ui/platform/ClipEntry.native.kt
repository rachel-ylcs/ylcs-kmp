package androidx.compose.ui.platform

import androidx.compose.runtime.Stable

/** Owned clipboard text and file paths; no platform clipboard handle is retained. */
@Stable
actual class ClipEntry private constructor(
    val plainText: String,
    val filePaths: List<String>,
    private val hasPlainText: Boolean,
    private val html: String? = null,
    private val url: String? = null,
) {
    actual val clipMetadata: ClipMetadata = ClipMetadata(buildSet {
        if (hasPlainText) add("text/plain")
        if (html != null) add("text/html")
        if (url != null || filePaths.isNotEmpty()) add("text/uri-list")
    })

    actual suspend fun readText(): String? = readPlainText() ?: readHtml() ?: readUrl()
    actual suspend fun readPlainText(): String? = if (hasPlainText) plainText else null
    actual suspend fun readHtml(): String? = html
    actual suspend fun readUrl(): String? = url ?: filePaths.firstOrNull()

    fun getPlainText(): String = plainText

    actual companion object {
        actual fun withText(plainText: String, html: String?): ClipEntry = ClipEntry(plainText, [], true, html)
        actual fun withUrl(url: String, plainText: String, html: String?): ClipEntry = ClipEntry(plainText, [], true, html, url)

        fun withPlainText(text: String): ClipEntry = ClipEntry(text, [], true)
        /** Copies file paths; receiving a drop does not open files or retain OS handles. */
        fun withFiles(files: List<String>, text: String? = null): ClipEntry = ClipEntry(text ?: "", files.toList(), text != null)
    }
}
