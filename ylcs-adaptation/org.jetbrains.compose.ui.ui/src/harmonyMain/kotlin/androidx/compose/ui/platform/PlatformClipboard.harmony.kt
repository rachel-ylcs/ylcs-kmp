@file:Suppress("DEPRECATION")

package androidx.compose.ui.platform

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

private const val PLAIN_TEXT = "text/plain"

actual class ClipMetadata internal constructor(val mimeTypes: Set<String>) {
    actual fun hasText(): Boolean = hasPlainText() || hasHtml() || hasUrl()
    actual fun hasPlainText(): Boolean = hasMimeType(PLAIN_TEXT)
    actual fun hasHtml(): Boolean = hasMimeType("text/html")
    actual fun hasUrl(): Boolean = hasMimeType("text/uri-list")

    fun hasMimeType(mimeType: String): Boolean = mimeTypes.any {
        it.equals(mimeType, ignoreCase = true) || mimeType == "*/*" || (mimeType.endsWith("/*") && it.substringBefore('/').equals(mimeType.substringBefore('/'), ignoreCase = true))
    }
}

actual class ClipEntry private constructor(
    private val loadPlainText: () -> String?,
    private val html: String? = null,
    private val url: String? = null,
) {
    actual val clipMetadata: ClipMetadata = ClipMetadata(buildSet {
        add(PLAIN_TEXT)
        if (html != null) add("text/html")
        if (url != null) add("text/uri-list")
    })

    actual suspend fun readText(): String? = readPlainText() ?: readHtml() ?: readUrl()
    actual suspend fun readPlainText(): String? = loadPlainText()
    actual suspend fun readHtml(): String? = html
    actual suspend fun readUrl(): String? = url

    fun getPlainText(): String? = loadPlainText()

    actual companion object {
        actual fun withText(plainText: String, html: String?): ClipEntry = ClipEntry({ plainText }, html)
        actual fun withUrl(url: String, plainText: String, html: String?): ClipEntry = ClipEntry({ plainText }, html, url)

        fun withPlainText(text: String): ClipEntry = ClipEntry({ text })

        internal fun fromClipboard(clipboard: NativeClipboard): ClipEntry = ClipEntry(clipboard::getText)
    }
}

internal actual fun createPlatformClipboard(): Clipboard = HarmonyClipboard

internal actual fun createPlatformClipboardManager(): ClipboardManager = HarmonyClipboard

/** Returns the text capability without reading pasteboard data or requesting paste access. */
@InternalComposeUiApi
fun Clipboard.harmonyHasPlainText(): Boolean? = if (this === HarmonyClipboard) nativeClipboard.hasText() else null

@InternalComposeUiApi
suspend fun writeHarmonyClipboardText(text: String) = HarmonyClipboard.setClipEntry(ClipEntry.withPlainText(text))

private object HarmonyClipboard : Clipboard, ClipboardManager {
    override val nativeClipboard = NativeClipboard()

    override suspend fun getClipEntry(): ClipEntry? = withContext(Dispatchers.IO) {
        nativeClipboard.getText()?.let(ClipEntry::withPlainText)
    }

    override suspend fun setClipEntry(clipEntry: ClipEntry?) = withContext(Dispatchers.IO) { setClip(clipEntry) }

    override fun getText(): AnnotatedString? = nativeClipboard.getText()?.let(::AnnotatedString)

    override fun setText(annotatedString: AnnotatedString) = nativeClipboard.setText(annotatedString.text)

    override fun hasText(): Boolean = nativeClipboard.hasText()

    override fun getClip(): ClipEntry? = if (hasText()) ClipEntry.fromClipboard(nativeClipboard) else null

    override fun setClip(clipEntry: ClipEntry?) {
        if (clipEntry == null) nativeClipboard.clear()
        else clipEntry.getPlainText()?.let(nativeClipboard::setText)
    }
}
