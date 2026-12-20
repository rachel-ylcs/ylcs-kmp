package love.yinlin.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.FrameWindowScope
import java.awt.Dimension

// See https://youtrack.jetbrains.com/issue/CMP-2285/Min-Max-size-window
@Suppress("UnusedReceiverParameter")
@Composable
fun Fixup.SwingWindowMinimize(scope: FrameWindowScope, minSize: DpSize) {
    LaunchedEffect(LocalDensity.current) {
        scope.window.minimumSize = Dimension(minSize.width.value.toInt(), minSize.height.value.toInt())
    }
}
