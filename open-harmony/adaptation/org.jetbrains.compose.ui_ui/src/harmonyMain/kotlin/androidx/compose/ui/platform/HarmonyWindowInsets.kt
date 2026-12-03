@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package androidx.compose.ui.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.IntRect
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.harmony.window.OH_WindowManager_GetWindowAvoidArea
import platform.harmony.window.WINDOW_MANAGER_AVOID_AREA_TYPE_CUTOUT
import platform.harmony.window.WINDOW_MANAGER_AVOID_AREA_TYPE_KEYBOARD
import platform.harmony.window.WINDOW_MANAGER_AVOID_AREA_TYPE_NAVIGATION_INDICATOR
import platform.harmony.window.WINDOW_MANAGER_AVOID_AREA_TYPE_SYSTEM
import platform.harmony.window.WINDOW_MANAGER_AVOID_AREA_TYPE_SYSTEM_GESTURE
import platform.harmony.window.WindowManager_AvoidArea
import platform.harmony.window.WindowManager_AvoidAreaType
import platform.harmony.window.WindowManager_Rect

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
        system = read(windowId, WINDOW_MANAGER_AVOID_AREA_TYPE_SYSTEM, viewport).insets()
        navigationBars = read(windowId, WINDOW_MANAGER_AVOID_AREA_TYPE_NAVIGATION_INDICATOR, viewport).insets()
        val cutout = read(windowId, WINDOW_MANAGER_AVOID_AREA_TYPE_CUTOUT, viewport)
        displayCutout = cutout.insets()
        displayCutouts = cutout.bounds()
        ime = read(windowId, WINDOW_MANAGER_AVOID_AREA_TYPE_KEYBOARD, viewport).insets()
        systemGestures = read(windowId, WINDOW_MANAGER_AVOID_AREA_TYPE_SYSTEM_GESTURE, viewport).insets()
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

    private fun read(windowId: Int, type: WindowManager_AvoidAreaType, viewport: IntRect): AvoidArea {
        if (windowId <= 0 || viewport.isEmpty) return AvoidArea.Empty
        return memScoped {
            val area = alloc<WindowManager_AvoidArea>()
            if (OH_WindowManager_GetWindowAvoidArea(windowId, type, area.ptr) != 0) return@memScoped AvoidArea.Empty
            AvoidArea(
                area.leftRect.localIntersection(viewport),
                area.topRect.localIntersection(viewport),
                area.rightRect.localIntersection(viewport),
                area.bottomRect.localIntersection(viewport),
                viewport.size.width,
                viewport.size.height,
            )
        }
    }

    private fun WindowManager_Rect.localIntersection(viewport: IntRect): IntRect {
        val right = (posX.toLong() + width.toLong()).coerceAtMost(viewport.right.toLong()).toInt()
        val bottom = (posY.toLong() + height.toLong()).coerceAtMost(viewport.bottom.toLong()).toInt()
        val left = maxOf(posX, viewport.left)
        val top = maxOf(posY, viewport.top)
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
            return rectangles.filterNot { it.isEmpty }.map {
                Rect(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat())
            }
        }

        companion object {
            val Empty = AvoidArea(IntRect.Zero, IntRect.Zero, IntRect.Zero, IntRect.Zero, 0, 0)
        }
    }
}
