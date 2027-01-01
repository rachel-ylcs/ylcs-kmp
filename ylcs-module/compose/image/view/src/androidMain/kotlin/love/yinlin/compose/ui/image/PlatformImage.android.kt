package love.yinlin.compose.ui.image

import android.view.View
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import love.yinlin.compose.image.data.AndroidPlatformImageAnimation
import love.yinlin.compose.image.data.RasterImageData
import love.yinlin.compose.image.decoder.AndroidAnimationFactory
import love.yinlin.compose.image.loader.ImageResult
import love.yinlin.compose.state.rememberFalse
import love.yinlin.compose.state.rememberState
import love.yinlin.compose.window.rememberOffScreenWindowState
import love.yinlin.exception.catchingNull

internal actual object PlatformImage {
    @Composable
    actual fun hardwareAllowed(): Boolean {
        val view = LocalView.current
        if (LocalInspectionMode.current || (view.isAttachedToWindow && !view.isHardwareAccelerated)) return false

        var target: View? = view

        while (target != null) {
            if (target.layerType == View.LAYER_TYPE_SOFTWARE) return false
            target = target.parent as? View
        }

        return true
    }

    @Composable
    actual fun rememberPlatformAnimatedPainter(result: ImageResult, state: ImageState): Painter? {
        val animation = (result.data as? RasterImageData)?.animation ?: return null
        val platform = animation.platform as? AndroidPlatformImageAnimation ?: return null

        // 接管已经解码好的实例不执行 I/O；首次组合可直接绘制系统播放器
        var drawable by rememberState(result) { platform.acquire() }
        var unsupported by rememberFalse(result)

        LaunchedEffect(result) {
            if (drawable != null) return@LaunchedEffect
            val decoded = catchingNull { AndroidAnimationFactory.create(animation) }
            if (decoded == null) unsupported = true
            else drawable = decoded
        }

        if (unsupported) return null

        val painter = remember(drawable) { drawable?.let(::AndroidAnimatedPainter) }
        if (painter != null) {
            val foreground by rememberOffScreenWindowState()
            val playing = state.isPlaying && state.visible && foreground

            LaunchedEffect(painter, playing) {
                painter.update(playing)
            }

            DisposableEffect(painter) {
                onDispose(painter::dispose)
            }

            return painter
        }

        // 等待独立系统播放器时显示 loader 已经取得的首帧
        return remember(result) {
            (result.data as RasterImageData).image.prepareToDraw()
            BitmapPainter((result.data as RasterImageData).image, filterQuality = animation.quality.filterQuality)
        }
    }
}
