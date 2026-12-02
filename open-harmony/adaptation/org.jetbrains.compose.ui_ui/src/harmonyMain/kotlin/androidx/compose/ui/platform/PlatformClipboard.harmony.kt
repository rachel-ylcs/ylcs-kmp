@file:Suppress("DEPRECATION")

package androidx.compose.ui.platform

import androidx.compose.ui.text.AnnotatedString

actual class NativeClipboard private constructor()

actual class ClipEntry private constructor(actual val clipMetadata: ClipMetadata)

internal actual fun createPlatformClipboard(): Clipboard = HarmonyClipboard

internal actual fun createPlatformClipboardManager(): ClipboardManager = HarmonyClipboard

private object HarmonyClipboard : Clipboard, ClipboardManager {
    override suspend fun getClipEntry(): ClipEntry? = null
    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        if (clipEntry != null) throw UnsupportedOperationException("OpenHarmony pasteboard is unavailable in this host")
    }

    override val nativeClipboard: NativeClipboard
        get() = throw UnsupportedOperationException("OpenHarmony pasteboard is unavailable in this host")

    override fun getText(): AnnotatedString? = null
    override fun setText(annotatedString: AnnotatedString) {
        throw UnsupportedOperationException("OpenHarmony pasteboard is unavailable in this host")
    }
}
