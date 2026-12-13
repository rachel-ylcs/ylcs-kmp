@file:OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyTouchEventType
import love.yinlin.platform.harmony.interop.HarmonyPixelmapType
import love.yinlin.platform.harmony.interop.HarmonyDensityInfoType
import love.yinlin.platform.harmony.interop.HarmonyFrameMetricsType
import kotlinx.cinterop.*
import platform.harmony.window.*
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndUpdate
import kotlin.concurrent.atomics.update

object HarmonyWindowManager {
    enum class AvoidAreaType { System, Cutout, SystemGesture, Keyboard, NavigationIndicator }

    data class Rect(val x: Int, val y: Int, val width: Int, val height: Int)

    data class AvoidArea(val top: Rect, val left: Rect, val right: Rect, val bottom: Rect)

    data class Properties(
        val windowRect: Rect,
        val drawableRect: Rect,
        val type: UInt,
        val isFullScreen: Boolean,
        val isLayoutFullScreen: Boolean,
        val focusable: Boolean,
        val touchable: Boolean,
    )

    data class MainWindowInfo(val displayId: ULong, val windowId: Int, val showing: Boolean, val label: String)

    class PixelmapList internal constructor(private var list: CPointer<CPointerVar<HarmonyPixelmapType>>?, val size: Int) : AutoCloseable {
        operator fun get(index: Int): Long? {
            require(index in 0 ..< size) { "The pixelmap index $index is outside 0 ..< $size" }
            return list?.get(index)?.rawValue?.toLong()
        }

        override fun close() {
            val current = list ?: return
            list = null
            OH_WindowManager_ReleaseMainWindowSnapshot(current.reinterpret())
        }
    }

    fun getWindowAvoidArea(windowId: Int, type: AvoidAreaType): AvoidArea? = memScoped {
        val area = alloc<WindowManager_AvoidArea>()
        if (OH_WindowManager_GetWindowAvoidArea(windowId, type.native, area.ptr) != 0) return@memScoped null
        AvoidArea(area.topRect.snapshot(), area.leftRect.snapshot(), area.rightRect.snapshot(), area.bottomRect.snapshot())
    }

    fun isWindowShown(windowId: Int): Boolean? = memScoped {
        val shown = alloc<BooleanVar>()
        if (OH_WindowManager_IsWindowShown(windowId, shown.ptr) != 0) null else shown.value
    }

    fun showWindow(windowId: Int): Int = OH_WindowManager_ShowWindow(windowId)

    fun setWindowTouchable(windowId: Int, touchable: Boolean): Int = OH_WindowManager_SetWindowTouchable(windowId, touchable)

    fun setWindowFocusable(windowId: Int, focusable: Boolean): Int = OH_WindowManager_SetWindowFocusable(windowId, focusable)

    fun setWindowBackgroundColor(windowId: Int, color: String): Int = OH_WindowManager_SetWindowBackgroundColor(windowId, color)

    fun setWindowBrightness(windowId: Int, brightness: Float): Int = OH_WindowManager_SetWindowBrightness(windowId, brightness)

    fun setWindowKeepScreenOn(windowId: Int, keepScreenOn: Boolean): Int = OH_WindowManager_SetWindowKeepScreenOn(windowId, keepScreenOn)

    fun setWindowPrivacyMode(windowId: Int, privacy: Boolean): Int = OH_WindowManager_SetWindowPrivacyMode(windowId, privacy)

    fun setWindowStatusBarEnabled(windowId: Int, enabled: Boolean, animation: Boolean): Int = OH_WindowManager_SetWindowStatusBarEnabled(windowId, enabled, animation)

    fun setWindowStatusBarColor(windowId: Int, color: Int): Int = OH_WindowManager_SetWindowStatusBarColor(windowId, color)

    fun setWindowNavigationBarEnabled(windowId: Int, enabled: Boolean, animation: Boolean): Int = OH_WindowManager_SetWindowNavigationBarEnabled(windowId, enabled, animation)

    fun getWindowProperties(windowId: Int): Properties? = memScoped {
        val properties = alloc<WindowManager_WindowProperties>()
        if (OH_WindowManager_GetWindowProperties(windowId, properties.ptr) != 0) return@memScoped null
        Properties(
            properties.windowRect.snapshot(),
            properties.drawableRect.snapshot(),
            properties.type,
            properties.isFullScreen,
            properties.isLayoutFullScreen,
            properties.focusable,
            properties.touchable,
        )
    }

    fun snapshot(windowId: Int, pixelmapAddress: Long): Int =
        OH_WindowManager_Snapshot(windowId, requireNotNull(pixelmapAddress.toCPointer<HarmonyPixelmapType>()))

    fun getAllWindowLayoutInfoList(displayId: Long): List<Rect> = memScoped {
        val list = alloc<CPointerVar<WindowManager_Rect>>()
        val size = alloc<ULongVar>()
        if (OH_WindowManager_GetAllWindowLayoutInfoList(displayId, list.ptr, size.ptr) != 0) return@memScoped []
        val items = list.value ?: return@memScoped []
        try { List(size.value.toInt()) { index -> items[index].snapshot() } }
        finally { OH_WindowManager_ReleaseAllWindowLayoutInfoList(items) }
    }

    fun injectTouchEvent(windowId: Int, eventAddress: Long, windowX: Int, windowY: Int): Int =
        OH_WindowManager_InjectTouchEvent(windowId, requireNotNull(eventAddress.toCPointer<HarmonyTouchEventType>()), windowX, windowY)

    fun getAllMainWindowInfo(): List<MainWindowInfo> = memScoped {
        val list = alloc<CPointerVar<WindowManager_MainWindowInfo>>()
        val size = alloc<ULongVar>()
        if (OH_WindowManager_GetAllMainWindowInfo(list.ptr, size.ptr) != 0) return@memScoped []
        val items = list.value ?: return@memScoped []
        try { List(size.value.toInt()) { index -> items[index].snapshot() } }
        finally { OH_WindowManager_ReleaseAllMainWindowInfo(items) }
    }

    fun getMainWindowSnapshot(windowIds: IntArray, cache: Boolean, callback: (PixelmapList) -> Unit): Int = memScoped {
        val ids = allocArray<IntVar>(maxOf(windowIds.size, 1))
        windowIds.forEachIndexed { index, id -> ids[index] = id }
        val config = cValue<WindowManager_WindowSnapshotConfig> { useCache = cache }
        check(snapshotOwner.compareAndSet(null, callback)) { "A main window snapshot callback is already registered" }
        val status = OH_WindowManager_GetMainWindowSnapshot(ids, windowIds.size.toULong(), config, snapshotCallback)
        if (status != 0) snapshotOwner.update { if (it === callback) null else it }
        status
    }

    fun lockCursor(windowId: Int, followMovement: Boolean): Int = OH_WindowManager_LockCursor(windowId, followMovement)

    fun unlockCursor(windowId: Int): Int = OH_WindowManager_UnlockCursor(windowId)

    fun getDensityInfo(windowId: Int): HarmonyDensityInfo? = memScoped {
        val info = alloc<CPointerVar<HarmonyDensityInfoType>>()
        if (OH_WindowManager_GetDensityInfoCopy(windowId, info.ptr) != 0) return@memScoped null
        info.value?.let { HarmonyDensityInfo(it, true) }
    }

    /** The metrics object is borrowed and valid until this callback returns. */
    fun registerFrameMetricsMeasuredCallback(windowId: Int, listener: (Int, HarmonyFrameMetrics?) -> Unit): Int {
        val previous = frameMetricsOwners.fetchAndUpdate { it + (windowId to listener) }[windowId]
        val status = OH_WindowManager_RegisterFrameMetricsMeasuredCallback(windowId, frameMetricsCallback)
        if (status != 0) frameMetricsOwners.update { if (previous == null) it - windowId else it + (windowId to previous) }
        return status
    }

    fun unregisterFrameMetricsMeasuredCallback(windowId: Int): Int {
        val status = OH_WindowManager_UnregisterFrameMetricsMeasuredCallback(windowId, frameMetricsCallback)
        if (status == 0) frameMetricsOwners.update { it - windowId }
        return status
    }

    /** The density information is borrowed and valid until this callback returns. */
    fun registerDensityInfoChangeCallback(windowId: Int, listener: (Int, HarmonyDensityInfo?) -> Unit): Int {
        val previous = densityOwners.fetchAndUpdate { it + (windowId to listener) }[windowId]
        val status = OH_WindowManager_RegisterDensityInfoChangeCallback(windowId, densityCallback)
        if (status != 0) densityOwners.update { if (previous == null) it - windowId else it + (windowId to previous) }
        return status
    }

    fun unregisterDensityInfoChangeCallback(windowId: Int): Int {
        val status = OH_WindowManager_UnregisterDensityInfoChangeCallback(windowId, densityCallback)
        if (status == 0) densityOwners.update { it - windowId }
        return status
    }

    private val AvoidAreaType.native: WindowManager_AvoidAreaType
        get() = when (this) {
            AvoidAreaType.System -> WINDOW_MANAGER_AVOID_AREA_TYPE_SYSTEM
            AvoidAreaType.Cutout -> WINDOW_MANAGER_AVOID_AREA_TYPE_CUTOUT
            AvoidAreaType.SystemGesture -> WINDOW_MANAGER_AVOID_AREA_TYPE_SYSTEM_GESTURE
            AvoidAreaType.Keyboard -> WINDOW_MANAGER_AVOID_AREA_TYPE_KEYBOARD
            AvoidAreaType.NavigationIndicator -> WINDOW_MANAGER_AVOID_AREA_TYPE_NAVIGATION_INDICATOR
        }

    private val snapshotOwner = AtomicReference<((PixelmapList) -> Unit)?>(null)

    private val frameMetricsOwners = AtomicReference<Map<Int, (Int, HarmonyFrameMetrics?) -> Unit>>(emptyMap())

    private val densityOwners = AtomicReference<Map<Int, (Int, HarmonyDensityInfo?) -> Unit>>(emptyMap())

    private val snapshotCallback = staticCFunction { pixelMaps: CPointer<CPointerVar<HarmonyPixelmapType>>?, size: ULong ->
        val receiver = snapshotOwner.exchange(null)
        val snapshots = PixelmapList(pixelMaps, size.toInt())
        try {
            if (receiver == null) snapshots.close()
            else receiver(snapshots)
        }
        catch (failure: Throwable) {
            snapshots.close()
            HarmonyLog.error("HarmonyWindowManager", failure.stackTraceToString())
        }
        Unit
    }

    private val frameMetricsCallback = staticCFunction { windowId: Int, metrics: CPointer<HarmonyFrameMetricsType>? ->
        val receiver = frameMetricsOwners.load()[windowId]
        if (receiver != null) {
            val borrowed = metrics?.let(::HarmonyFrameMetrics)
            try { receiver(windowId, borrowed) }
            catch (failure: Throwable) { HarmonyLog.error("HarmonyWindowManager", failure.stackTraceToString()) }
            finally { borrowed?.invalidate() }
        }
    }

    private val densityCallback = staticCFunction { windowId: Int, info: CPointer<HarmonyDensityInfoType>? ->
        val receiver = densityOwners.load()[windowId]
        if (receiver != null) {
            val borrowed = info?.let { HarmonyDensityInfo(it, false) }
            try { receiver(windowId, borrowed) }
            catch (failure: Throwable) { HarmonyLog.error("HarmonyWindowManager", failure.stackTraceToString()) }
            finally { borrowed?.close() }
        }
    }
}

private fun WindowManager_Rect.snapshot() = HarmonyWindowManager.Rect(posX, posY, width.toInt(), height.toInt())

private fun WindowManager_MainWindowInfo.snapshot() = HarmonyWindowManager.MainWindowInfo(displayId, windowId, showing, label?.toKString() ?: "")
