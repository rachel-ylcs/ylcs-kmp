package love.yinlin.compose.ui

import androidx.compose.ui.geometry.Rect

interface HarmonyPlatformView {
    fun place(bounds: Rect, visibleBounds: Rect)
    fun hide()
}
