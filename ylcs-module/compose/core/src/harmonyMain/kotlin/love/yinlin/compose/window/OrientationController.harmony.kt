package love.yinlin.compose.window

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.runtime.Stable
import love.yinlin.foundation.PlatformContextProvider

@Stable
actual class OrientationController {
    actual fun getOrientation(context: PlatformContextProvider): Orientation =
        harmonyWindowOrientations[context]?.current ?: Orientation.Vertical

    actual fun setOrientation(context: PlatformContextProvider, orientation: Orientation) {
        harmonyWindowOrientations[context]?.set(orientation)
    }

    actual fun rotate(context: PlatformContextProvider) {
        val window = harmonyWindowOrientations[context] ?: return
        window.set(if (window.current == Orientation.Horizontal) Orientation.Vertical else Orientation.Horizontal)
    }

    actual fun store(context: PlatformContextProvider) {
        harmonyWindowOrientations[context]?.set(null)
    }
}
