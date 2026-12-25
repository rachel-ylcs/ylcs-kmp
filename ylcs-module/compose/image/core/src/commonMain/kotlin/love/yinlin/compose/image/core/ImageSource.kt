package love.yinlin.compose.image.core

interface ImageSource {
    val inputs: List<ImageInput>
    val options: ImageOptions

    companion object {
        operator fun invoke(input: ImageInput, options: ImageOptions = ImageOptions.Default): ImageSource =
            DefaultImageSource([input], options)

        operator fun invoke(inputs: List<ImageInput>, options: ImageOptions = ImageOptions.Default): ImageSource =
            DefaultImageSource(inputs.toList(), options)
    }
}

private data class DefaultImageSource(override val inputs: List<ImageInput>, override val options: ImageOptions) : ImageSource {
    init {
        require(inputs.isNotEmpty())
    }
}
