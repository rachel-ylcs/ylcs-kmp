package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable

@Stable
internal data class DefaultImageSource(
    override val inputs: List<ImageInput>,
    override val options: ImageOptions
) : ImageSource {
    init {
        require(inputs.isNotEmpty())
    }
}
