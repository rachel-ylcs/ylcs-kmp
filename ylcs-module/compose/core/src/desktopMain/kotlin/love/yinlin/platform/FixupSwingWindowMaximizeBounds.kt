package love.yinlin.platform

import androidx.compose.ui.awt.ComposeWindow
import java.awt.Rectangle

// See https://github.com/JetBrains/compose-multiplatform/issues/1724
@Suppress("FunctionName", "UnusedReceiverParameter")
fun Fixup.SwingWindowMaximizeBounds(window: ComposeWindow) {
    Platform.use(Platform.Windows) {
        val screenBounds = window.graphicsConfiguration.bounds
        val screenInsets = window.toolkit.getScreenInsets(window.graphicsConfiguration)
        window.maximizedBounds = Rectangle(
            screenBounds.x + screenInsets.left,
            screenBounds.y + screenInsets.top,
            screenBounds.width - screenInsets.left - screenInsets.right,
            screenBounds.height - screenInsets.top - screenInsets.bottom
        )
    }
}
