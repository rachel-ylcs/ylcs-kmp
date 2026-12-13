@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.ui.*

object HarmonyDisplayManager {
    enum class Rotation { R0, R90, R180, R270 }

    enum class Orientation { Portrait, Landscape, PortraitInverted, LandscapeInverted, Unknown }

    enum class State { Unknown, Off, On, Doze, DozeSuspend, Vr, OnSuspend }

    enum class FoldDisplayMode { Unknown, Full, Main, Sub, Coordination }

    enum class SourceMode { None, Main, Mirror, Extend, Alone }

    data class Point(val x: Int, val y: Int)

    data class Rect(val left: Int, val top: Int, val width: UInt, val height: UInt)

    data class WaterfallArea(val left: Rect, val top: Rect, val right: Rect, val bottom: Rect)

    data class CutoutInfo(val bounds: List<Rect>, val waterfall: WaterfallArea)

    data class DisplayInfo(
        val id: UInt,
        val name: String,
        val isAlive: Boolean,
        val width: Int,
        val height: Int,
        val physicalWidth: Int,
        val physicalHeight: Int,
        val refreshRate: UInt,
        val availableWidth: UInt,
        val availableHeight: UInt,
        val densityDpi: Float,
        val densityPixels: Float,
        val scaledDensity: Float,
        val xDpi: Float,
        val yDpi: Float,
        val rotation: Rotation,
        val state: State,
        val orientation: Orientation,
        val hdrFormats: List<UInt>,
        val colorSpaces: List<UInt>,
    )

    fun getDefaultDisplayVirtualPixelRatio(): Float = memScoped {
        val value = alloc<FloatVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayVirtualPixelRatio(value.ptr) == DISPLAY_MANAGER_OK && value.value.isFinite() && value.value > 0f) value.value else 1f
    }

    fun getDefaultDisplayId(): ULong? = memScoped {
        val value = alloc<ULongVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayId(value.ptr) != DISPLAY_MANAGER_OK) null else value.value
    }

    fun getDefaultDisplayWidth(): Int? = memScoped {
        val value = alloc<IntVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayWidth(value.ptr) != DISPLAY_MANAGER_OK) null else value.value
    }

    fun getDefaultDisplayHeight(): Int? = memScoped {
        val value = alloc<IntVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayHeight(value.ptr) != DISPLAY_MANAGER_OK) null else value.value
    }

    fun getDefaultDisplayRotation(): Rotation? = memScoped {
        val value = alloc<UIntVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayRotation(value.ptr) != DISPLAY_MANAGER_OK) null else Rotation.entries.getOrNull(value.value.toInt())
    }

    fun getDefaultDisplayOrientation(): Orientation? = memScoped {
        val value = alloc<UIntVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayOrientation(value.ptr) != DISPLAY_MANAGER_OK) null else Orientation.entries.getOrNull(value.value.toInt())
    }

    fun getDefaultDisplayRefreshRate(): UInt? = memScoped {
        val value = alloc<UIntVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayRefreshRate(value.ptr) != DISPLAY_MANAGER_OK) null else value.value
    }

    fun getDefaultDisplayDensityDpi(): Int? = memScoped {
        val value = alloc<IntVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayDensityDpi(value.ptr) != DISPLAY_MANAGER_OK) null else value.value
    }

    fun getDefaultDisplayDensityPixels(): Float? = memScoped {
        val value = alloc<FloatVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayDensityPixels(value.ptr) != DISPLAY_MANAGER_OK) null else value.value
    }

    fun getDefaultDisplayScaledDensity(): Float? = memScoped {
        val value = alloc<FloatVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayScaledDensity(value.ptr) != DISPLAY_MANAGER_OK) null else value.value
    }

    fun getDefaultDisplayDensityXdpi(): Float? = memScoped {
        val value = alloc<FloatVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayDensityXdpi(value.ptr) != DISPLAY_MANAGER_OK) null else value.value
    }

    fun getDefaultDisplayDensityYdpi(): Float? = memScoped {
        val value = alloc<FloatVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayDensityYdpi(value.ptr) != DISPLAY_MANAGER_OK) null else value.value
    }

    fun createAllDisplays(): List<DisplayInfo> = memScoped {
        val displays = alloc<CPointerVar<NativeDisplayManager_DisplaysInfo>>()
        if (OH_NativeDisplayManager_CreateAllDisplays(displays.ptr) != DISPLAY_MANAGER_OK) return@memScoped []
        val info = displays.value ?: return@memScoped []
        try {
            val items = info.pointed.displaysInfo ?: return@memScoped []
            List(info.pointed.displaysLength.toInt()) { index -> items[index].snapshot() }
        }
        finally { OH_NativeDisplayManager_DestroyAllDisplays(info) }
    }

    fun createDisplayById(displayId: UInt): DisplayInfo? = memScoped {
        val display = alloc<CPointerVar<NativeDisplayManager_DisplayInfo>>()
        if (OH_NativeDisplayManager_CreateDisplayById(displayId, display.ptr) != DISPLAY_MANAGER_OK) return@memScoped null
        val info = display.value ?: return@memScoped null
        try { info.pointed.snapshot() }
        finally { OH_NativeDisplayManager_DestroyDisplay(info) }
    }

    fun createPrimaryDisplay(): DisplayInfo? = memScoped {
        val display = alloc<CPointerVar<NativeDisplayManager_DisplayInfo>>()
        if (OH_NativeDisplayManager_CreatePrimaryDisplay(display.ptr) != DISPLAY_MANAGER_OK) return@memScoped null
        val info = display.value ?: return@memScoped null
        try { info.pointed.snapshot() }
        finally { OH_NativeDisplayManager_DestroyDisplay(info) }
    }

    fun createDisplayCutoutInfo(): CutoutInfo? = memScoped {
        val cutout = alloc<CPointerVar<NativeDisplayManager_CutoutInfo>>()
        if (OH_NativeDisplayManager_CreateDefaultDisplayCutoutInfo(cutout.ptr) != DISPLAY_MANAGER_OK) return@memScoped null
        val info = cutout.value ?: return@memScoped null
        try {
            val rects = info.pointed.boundingRects
            val length = info.pointed.boundingRectsLength
            val bounds = if (rects == null || length <= 0) [] else List(length) { index -> rects[index].snapshot() }
            val waterfall = info.pointed.waterfallDisplayAreaRects
            CutoutInfo(bounds, WaterfallArea(waterfall.left.snapshot(), waterfall.top.snapshot(), waterfall.right.snapshot(), waterfall.bottom.snapshot()))
        }
        finally { OH_NativeDisplayManager_DestroyDefaultDisplayCutoutInfo(info) }
    }

    fun createAvailableArea(displayId: ULong): Rect? = memScoped {
        val area = alloc<CPointerVar<NativeDisplayManager_Rect>>()
        if (OH_NativeDisplayManager_CreateAvailableArea(displayId, area.ptr) != DISPLAY_MANAGER_OK) return@memScoped null
        val rect = area.value ?: return@memScoped null
        try { rect.pointed.snapshot() }
        finally { OH_NativeDisplayManager_DestroyAvailableArea(rect) }
    }

    fun isFoldable(): Boolean = OH_NativeDisplayManager_IsFoldable()

    fun getFoldDisplayMode(): FoldDisplayMode? = memScoped {
        val value = alloc<UIntVar>()
        if (OH_NativeDisplayManager_GetFoldDisplayMode(value.ptr) != DISPLAY_MANAGER_OK) null else FoldDisplayMode.entries.getOrNull(value.value.toInt())
    }

    fun getDisplaySourceMode(displayId: ULong): SourceMode? = memScoped {
        val value = alloc<UIntVar>()
        if (OH_NativeDisplayManager_GetDisplaySourceMode(displayId, value.ptr) != DISPLAY_MANAGER_OK) null else SourceMode.entries.getOrNull(value.value.toInt())
    }

    fun getDisplayPosition(displayId: ULong): Point? = memScoped {
        val x = alloc<IntVar>()
        val y = alloc<IntVar>()
        if (OH_NativeDisplayManager_GetDisplayPosition(displayId, x.ptr, y.ptr) != DISPLAY_MANAGER_OK) null else Point(x.value, y.value)
    }

    fun registerDisplayChangeListener(listener: (ULong) -> Unit): UInt? {
        check(displayChangeOwner == null) { "A display change listener is already registered" }
        displayChangeOwner = listener
        return registerListener({ OH_NativeDisplayManager_RegisterDisplayChangeListener(displayChangeCallback, it.ptr) }) { displayChangeOwner = null }
    }

    fun unregisterDisplayChangeListener(index: UInt): UInt {
        val status = OH_NativeDisplayManager_UnregisterDisplayChangeListener(index)
        if (status == DISPLAY_MANAGER_OK) displayChangeOwner = null
        return status
    }

    fun registerFoldDisplayModeChangeListener(listener: (FoldDisplayMode) -> Unit): UInt? {
        check(foldModeChangeOwner == null) { "A fold display mode listener is already registered" }
        foldModeChangeOwner = listener
        return registerListener({ OH_NativeDisplayManager_RegisterFoldDisplayModeChangeListener(foldModeChangeCallback, it.ptr) }) { foldModeChangeOwner = null }
    }

    fun unregisterFoldDisplayModeChangeListener(index: UInt): UInt {
        val status = OH_NativeDisplayManager_UnregisterFoldDisplayModeChangeListener(index)
        if (status == DISPLAY_MANAGER_OK) foldModeChangeOwner = null
        return status
    }

    fun registerAvailableAreaChangeListener(listener: (ULong) -> Unit): UInt? {
        check(availableAreaChangeOwner == null) { "An available area change listener is already registered" }
        availableAreaChangeOwner = listener
        return registerListener({ OH_NativeDisplayManager_RegisterAvailableAreaChangeListener(availableAreaChangeCallback, it.ptr) }) { availableAreaChangeOwner = null }
    }

    fun unregisterAvailableAreaChangeListener(index: UInt): UInt {
        val status = OH_NativeDisplayManager_UnregisterAvailableAreaChangeListener(index)
        if (status == DISPLAY_MANAGER_OK) availableAreaChangeOwner = null
        return status
    }

    fun registerDisplayAddListener(listener: (ULong) -> Unit): UInt? {
        check(displayAddOwner == null) { "A display add listener is already registered" }
        displayAddOwner = listener
        return registerListener({ OH_NativeDisplayManager_RegisterDisplayAddListener(displayAddCallback, it.ptr) }) { displayAddOwner = null }
    }

    fun unregisterDisplayAddListener(index: UInt): UInt {
        val status = OH_NativeDisplayManager_UnregisterDisplayAddListener(index)
        if (status == DISPLAY_MANAGER_OK) displayAddOwner = null
        return status
    }

    fun registerDisplayRemoveListener(listener: (ULong) -> Unit): UInt? {
        check(displayRemoveOwner == null) { "A display remove listener is already registered" }
        displayRemoveOwner = listener
        return registerListener({ OH_NativeDisplayManager_RegisterDisplayRemoveListener(displayRemoveCallback, it.ptr) }) { displayRemoveOwner = null }
    }

    fun unregisterDisplayRemoveListener(index: UInt): UInt {
        val status = OH_NativeDisplayManager_UnregisterDisplayRemoveListener(index)
        if (status == DISPLAY_MANAGER_OK) displayRemoveOwner = null
        return status
    }

    private inline fun registerListener(register: (UIntVar) -> UInt, clear: () -> Unit): UInt? {
        val index = memScoped {
            val value = alloc<UIntVar>()
            if (register(value) != DISPLAY_MANAGER_OK) null else value.value
        }
        if (index == null) clear()
        return index
    }

    private var displayChangeOwner: ((ULong) -> Unit)? = null

    private var foldModeChangeOwner: ((FoldDisplayMode) -> Unit)? = null

    private var availableAreaChangeOwner: ((ULong) -> Unit)? = null

    private var displayAddOwner: ((ULong) -> Unit)? = null

    private var displayRemoveOwner: ((ULong) -> Unit)? = null

    private val displayChangeCallback = staticCFunction { displayId: ULong ->
        val receiver = displayChangeOwner
        if (receiver != null) receiver(displayId)
    }

    private val foldModeChangeCallback = staticCFunction { mode: UInt ->
        val receiver = foldModeChangeOwner
        if (receiver != null) receiver(FoldDisplayMode.entries.getOrNull(mode.toInt()) ?: FoldDisplayMode.Unknown)
    }

    private val availableAreaChangeCallback = staticCFunction { displayId: ULong ->
        val receiver = availableAreaChangeOwner
        if (receiver != null) receiver(displayId)
    }

    private val displayAddCallback = staticCFunction { displayId: ULong ->
        val receiver = displayAddOwner
        if (receiver != null) receiver(displayId)
    }

    private val displayRemoveCallback = staticCFunction { displayId: ULong ->
        val receiver = displayRemoveOwner
        if (receiver != null) receiver(displayId)
    }
}

private fun NativeDisplayManager_Rect.snapshot() = HarmonyDisplayManager.Rect(left, top, width, height)

private fun NativeDisplayManager_DisplayInfo.snapshot() = HarmonyDisplayManager.DisplayInfo(
    id = id,
    name = name.toKString(),
    isAlive = isAlive,
    width = width,
    height = height,
    physicalWidth = physicalWidth,
    physicalHeight = physicalHeight,
    refreshRate = refreshRate,
    availableWidth = availableWidth,
    availableHeight = availableHeight,
    densityDpi = densityDPI,
    densityPixels = densityPixels,
    scaledDensity = scaledDensity,
    xDpi = xDPI,
    yDpi = yDPI,
    rotation = HarmonyDisplayManager.Rotation.entries.getOrNull(rotation.toInt()) ?: HarmonyDisplayManager.Rotation.R0,
    state = HarmonyDisplayManager.State.entries.getOrNull(state.toInt()) ?: HarmonyDisplayManager.State.Unknown,
    orientation = HarmonyDisplayManager.Orientation.entries.getOrNull(orientation.toInt()) ?: HarmonyDisplayManager.Orientation.Unknown,
    hdrFormats = hdrFormats(),
    colorSpaces = colorSpaces(),
)

private fun NativeDisplayManager_DisplayInfo.hdrFormats(): List<UInt> {
    val format = hdrFormat ?: return []
    val values = format.pointed.hdrFormats ?: return []
    return List(format.pointed.hdrFormatLength.toInt()) { index -> values[index] }
}

private fun NativeDisplayManager_DisplayInfo.colorSpaces(): List<UInt> {
    val space = colorSpace ?: return []
    val values = space.pointed.colorSpaces ?: return []
    return List(space.pointed.colorSpaceLength.toInt()) { index -> values[index] }
}
