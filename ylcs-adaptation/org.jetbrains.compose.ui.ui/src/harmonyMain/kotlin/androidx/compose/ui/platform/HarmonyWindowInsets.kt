package androidx.compose.ui.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.IntRect
import love.yinlin.platform.harmony.core.HarmonyWindowManager
import love.yinlin.platform.harmony.core.HarmonyWindowManager.AvoidAreaType

internal class HarmonyWindowInsets : PlatformWindowInsets {
    private var system by mutableStateOf(PlatformInsets.Zero)
    override var navigationBars by mutableStateOf(PlatformInsets.Zero)
        private set
    override var displayCutout by mutableStateOf(PlatformInsets.Zero)
        private set
    override var displayCutouts by mutableStateOf<List<Rect>>([])
        private set
    override var ime by mutableStateOf(PlatformInsets.Zero)
        private set
    override var systemGestures by mutableStateOf(PlatformInsets.Zero)
        private set

    override val statusBars = PlatformInsets(
        getLeft = { (system.left - navigationBars.left).coerceAtLeast(0) },
        getTop = { (system.top - navigationBars.top).coerceAtLeast(0) },
        getRight = { (system.right - navigationBars.right).coerceAtLeast(0) },
        getBottom = { (system.bottom - navigationBars.bottom).coerceAtLeast(0) },
    )
    override val systemBars = PlatformInsets(
        getLeft = { maxOf(system.left, navigationBars.left) },
        getTop = { maxOf(system.top, navigationBars.top) },
        getRight = { maxOf(system.right, navigationBars.right) },
        getBottom = { maxOf(system.bottom, navigationBars.bottom) },
    )
    override val cutoutPath: Path?
        get() = displayCutouts.takeIf { it.isNotEmpty() }?.let { cutouts ->
            Path().apply { cutouts.forEach { addRect(it) } }
        }

    fun update(windowId: Int, viewport: IntRect) {
        system = read(windowId, AvoidAreaType.System, viewport).insets()
        navigationBars = read(windowId, AvoidAreaType.NavigationIndicator, viewport).insets()
        val cutout = read(windowId, AvoidAreaType.Cutout, viewport)
        displayCutout = cutout.insets()
        displayCutouts = cutout.bounds()
        ime = read(windowId, AvoidAreaType.Keyboard, viewport).insets()
        systemGestures = read(windowId, AvoidAreaType.SystemGesture, viewport).insets()
    }

    override fun excluding(safeInsets: Boolean, ime: Boolean): PlatformWindowInsets {
        if (!safeInsets && !ime) return this
        val excludeIme = ime
        return object : PlatformWindowInsets {
            override val statusBars get() = if (safeInsets) PlatformInsets.Zero else this@HarmonyWindowInsets.statusBars
            override val navigationBars get() = if (safeInsets) PlatformInsets.Zero else this@HarmonyWindowInsets.navigationBars
            override val systemBars get() = if (safeInsets) PlatformInsets.Zero else this@HarmonyWindowInsets.systemBars
            override val displayCutout get() = if (safeInsets) PlatformInsets.Zero else this@HarmonyWindowInsets.displayCutout
            override val displayCutouts get() = if (safeInsets) [] else this@HarmonyWindowInsets.displayCutouts
            override val cutoutPath get() = if (safeInsets) null else this@HarmonyWindowInsets.cutoutPath
            override val ime get() = if (excludeIme) PlatformInsets.Zero else this@HarmonyWindowInsets.ime
            override val systemGestures get() = this@HarmonyWindowInsets.systemGestures
        }
    }

    private fun read(windowId: Int, type: AvoidAreaType, viewport: IntRect): AvoidArea {
        if (windowId <= 0 || viewport.isEmpty) return AvoidArea.Empty
        (val top, val left, val right, val bottom) = HarmonyWindowManager.getWindowAvoidArea(windowId, type) ?: return AvoidArea.Empty
        return AvoidArea(
            left.localIntersection(viewport),
            top.localIntersection(viewport),
            right.localIntersection(viewport),
            bottom.localIntersection(viewport),
            viewport.size.width,
            viewport.size.height,
        )
    }

    private fun HarmonyWindowManager.Rect.localIntersection(viewport: IntRect): IntRect {
        val right = (x.toLong() + width.toLong()).coerceAtMost(viewport.right.toLong()).toInt()
        val bottom = (y.toLong() + height.toLong()).coerceAtMost(viewport.bottom.toLong()).toInt()
        val left = maxOf(x, viewport.left)
        val top = maxOf(y, viewport.top)
        if (left >= right || top >= bottom) return IntRect.Zero
        return IntRect(left - viewport.left, top - viewport.top, right - viewport.left, bottom - viewport.top)
    }

    private class AvoidArea(
        private val left: IntRect,
        private val top: IntRect,
        private val right: IntRect,
        private val bottom: IntRect,
        private val width: Int,
        private val height: Int,
    ) {
        fun insets(): PlatformInsets = PlatformInsets(
            left = if (left.left == 0) left.width else 0,
            top = if (top.top == 0) top.height else 0,
            right = if (right.right == width) right.width else 0,
            bottom = if (bottom.bottom == height) bottom.height else 0,
        )

        fun bounds(): List<Rect> {
            val rectangles: List<IntRect> = [left, top, right, bottom]
            return rectangles.filterNot { it.isEmpty }.map { (val left, val top, val right, val bottom) ->
                Rect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
            }
        }

        companion object {
            val Empty = AvoidArea(IntRect.Zero, IntRect.Zero, IntRect.Zero, IntRect.Zero, 0, 0)
        }
    }
}
