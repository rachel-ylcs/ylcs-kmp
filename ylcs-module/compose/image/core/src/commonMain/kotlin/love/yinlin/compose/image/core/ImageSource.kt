package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable

@Stable
interface ImageSource {
    val inputs: List<ImageInput>
    val options: ImageOptions

    companion {
        operator fun invoke(input: ImageInput, options: ImageOptions = ImageOptions.Default): ImageSource = DefaultImageSource([input], options)

        operator fun invoke(inputs: List<ImageInput>, options: ImageOptions = ImageOptions.Default): ImageSource = DefaultImageSource(inputs.toList(), options)
    }
}
