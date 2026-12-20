package androidx.compose.foundation.content

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.platform.ClipEntry

@ExperimentalFoundationApi
actual class PlatformTransferableContent internal constructor()

@ExperimentalFoundationApi
actual fun TransferableContent.hasMediaType(mediaType: MediaType): Boolean = clipMetadata.hasMimeType(mediaType.representation)

internal actual fun ClipEntry.readAllPlainText(): String? = getPlainText()
