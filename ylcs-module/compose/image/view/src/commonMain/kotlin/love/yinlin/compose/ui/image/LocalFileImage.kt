package love.yinlin.compose.ui.image

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import love.yinlin.compose.image.core.ImageOptions
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.graphics.ImageQuality
import love.yinlin.foundation.fs.File
import love.yinlin.compose.image.standard.FileImageInput

@Composable
fun LocalFileImage(
    source: File?,
    modifier: Modifier = Modifier,
    state: ImageState = rememberImageState(),
    version: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
    alignment: Alignment = Alignment.Center,
    alpha: Float = 1f,
    onClick: (() -> Unit)? = null,
    contentDescription: String = "",
    placeholder: ImagePlaceholder = ImagePlaceholder.Default,
    options: ImageOptions = ImageOptions.Default,
    key: String? = null,
    quality: ImageQuality = options.quality,
) {
    val input = remember(source) {
        if (source != null) FileImageInput(source) else null
    }

    val imageSource = remember(input, version, key, options, quality) {
        input?.let { ImageSource(it, options.copy(key = key ?: version ?: options.key, quality = quality)) }
    }

    BasicImage(
        imageSource,
        modifier = modifier,
        state = state,
        contentScale = contentScale,
        alignment = alignment,
        alpha = alpha,
        onClick = onClick,
        contentDescription = contentDescription,
        placeholder = placeholder,
    )
}
