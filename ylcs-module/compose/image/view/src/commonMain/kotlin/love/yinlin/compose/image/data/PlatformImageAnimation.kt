package love.yinlin.compose.image.data

import androidx.compose.runtime.Stable

@Stable
internal interface PlatformImageAnimation {
    fun cacheCopy(): PlatformImageAnimation
}
