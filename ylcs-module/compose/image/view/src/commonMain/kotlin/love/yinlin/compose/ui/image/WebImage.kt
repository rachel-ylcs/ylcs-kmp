package love.yinlin.compose.ui.image

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import love.yinlin.compose.image.core.ImageOptions
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.graphics.ImageQuality
import love.yinlin.compose.image.network.UrlImageInput

@Composable
fun WebImage(
    source: String?,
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
    headers: Map<String, String> = emptyMap(),
) {
    val input = remember(source, headers) {
        if (source.isNullOrBlank()) null else UrlImageInput(source, headers)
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
