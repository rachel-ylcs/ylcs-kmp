package love.yinlin.compose.image.input

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageInput
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.image.network.UrlImageInput
import love.yinlin.compose.image.standard.FileImageInput
import io.ktor.http.decodeURLPart
import love.yinlin.foundation.fs.File
import love.yinlin.platform.Platform
import love.yinlin.platform.platform

@Stable
object ImageSources {
    private fun imageFileUriPath(uri: String, windows: Boolean): String {
        val path = uri.substringAfter(':').removePrefix("//")
        require(path.startsWith('/')) { "Only local file URIs are supported" }

        val decoded = path.decodeURLPart()
        // file:///C:/... 的首个斜线是 URI 语法，Windows 盘符路径不能保留它
        return if (windows && decoded.length >= 3 && decoded[1].isLetter() && decoded[2] == ':') decoded.substring(1) else decoded
    }

    fun resource(path: String): ResourceImageInput {
        val start = path.indexOf("composeResources/")
        require(start >= 0) { "Expected a Compose resource path" }
        return ResourceImageInput(path.substring(start).decodeURLPart())
    }

    fun from(uri: String): ImageSource = ImageSource(input(uri))

    fun input(uri: String): ImageInput = when {
        uri.startsWith("https://", true) || uri.startsWith("http://", true) -> UrlImageInput(uri)
        uri.startsWith("composeResources/") || uri.startsWith("file:///compose_resource/") || (uri.startsWith("file:///android_asset/") && uri.contains("/composeResources/")) || (uri.startsWith("jar:") && uri.contains("/composeResources/")) -> resource(uri)
        uri.startsWith("file:", true) -> FileImageInput(File(imageFileUriPath(uri, platform in [Platform.Windows, Platform.WindowsNative])))
        else -> FileImageInput(File(uri))
    }
}
