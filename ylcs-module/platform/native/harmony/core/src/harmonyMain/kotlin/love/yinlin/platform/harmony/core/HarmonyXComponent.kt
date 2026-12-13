@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyAccessibilityProviderType
import love.yinlin.platform.harmony.interop.HarmonyArkUINodeType
import love.yinlin.platform.harmony.interop.HarmonyArkUIInputEventType
import love.yinlin.platform.harmony.interop.HarmonyExtraMouseEventInfoType
import kotlinx.cinterop.*
import platform.harmony.ui.*

class HarmonyXComponent private constructor(private val component: HarmonyXComponentHandle) {
    val id: String = memScoped {
        val buffer = allocArray<ByteVar>(OH_XCOMPONENT_ID_LEN_MAX.toInt() + 1)
        val size = alloc<ULongVar> { value = OH_XCOMPONENT_ID_LEN_MAX.toULong() + 1UL }
        check(OH_NativeXComponent_GetXComponentId(component, buffer, size.ptr) == 0)
        buffer.toKString()
    }

    fun <T> withNativeHandle(block: (COpaquePointer) -> T): T = block(component)

    fun size(window: HarmonySurfaceWindow): HarmonySurfaceSize = memScoped {
        val width = alloc<ULongVar>()
        val height = alloc<ULongVar>()
        check(OH_NativeXComponent_GetXComponentSize(component, window.handle, width.ptr, height.ptr) == 0)
        check(width.value <= Int.MAX_VALUE.toULong() && height.value <= Int.MAX_VALUE.toULong())
        HarmonySurfaceSize(width.value.toInt(), height.value.toInt())
    }

    fun keyEvent(): HarmonyKeyEvent? = memScoped {
        val event = alloc<HarmonyXComponentKeyEventHandleVar>()
        val action = alloc<OH_NativeXComponent_KeyActionVar>()
        val code = alloc<OH_NativeXComponent_KeyCodeVar>()
        if (OH_NativeXComponent_GetKeyEvent(component, event.ptr) != 0 ||
            OH_NativeXComponent_GetKeyEventAction(event.value, action.ptr) != 0 ||
            OH_NativeXComponent_GetKeyEventCode(event.value, code.ptr) != 0) return@memScoped null
        val keyAction = when (action.value) {
            OH_NATIVEXCOMPONENT_KEY_ACTION_DOWN -> HarmonyKeyAction.Down
            OH_NATIVEXCOMPONENT_KEY_ACTION_UP -> HarmonyKeyAction.Up
            else -> return@memScoped null
        }
        val modifiers = alloc<ULongVar>()
        if (OH_NativeXComponent_GetKeyEventModifierKeyStates(event.value, modifiers.ptr) != 0) return@memScoped null
        val sourceType = alloc<UIntVar>()
        val deviceId = alloc<LongVar>()
        val timestamp = alloc<LongVar>()
        val numLock = alloc<BooleanVar>()
        val capsLock = alloc<BooleanVar>()
        val scrollLock = alloc<BooleanVar>()
        OH_NativeXComponent_GetKeyEventSourceType(event.value, sourceType.ptr)
        OH_NativeXComponent_GetKeyEventDeviceId(event.value, deviceId.ptr)
        OH_NativeXComponent_GetKeyEventTimestamp(event.value, timestamp.ptr)
        OH_NativeXComponent_GetKeyEventNumLockState(event.value, numLock.ptr)
        OH_NativeXComponent_GetKeyEventCapsLockState(event.value, capsLock.ptr)
        OH_NativeXComponent_GetKeyEventScrollLockState(event.value, scrollLock.ptr)
        HarmonyKeyEvent(keyAction, code.value, modifiers.value, sourceType.value, deviceId.value, timestamp.value, numLock.value, capsLock.value, scrollLock.value)
    }

    fun mouseEvent(window: HarmonySurfaceWindow): HarmonyMouseEvent? = memScoped {
        val event = alloc<OH_NativeXComponent_MouseEvent>()
        if (OH_NativeXComponent_GetMouseEvent(component, window.handle, event.ptr) != 0) return@memScoped null
        HarmonyMouseEvent(event.action, event.button, event.x, event.y, event.screenX, event.screenY, event.timestamp)
    }

    fun getOffset(window: HarmonySurfaceWindow): HarmonySurfaceOffset? = memScoped {
        val x = alloc<DoubleVar>()
        val y = alloc<DoubleVar>()
        if (OH_NativeXComponent_GetXComponentOffset(component, window.handle, x.ptr, y.ptr) != 0) null else HarmonySurfaceOffset(x.value, y.value)
    }

    fun getHistoricalPoints(window: HarmonySurfaceWindow): List<HarmonyHistoricalPoint> = memScoped {
        val size = alloc<IntVar>()
        val points = alloc<CPointerVar<OH_NativeXComponent_HistoricalPoint>>()
        if (OH_NativeXComponent_GetHistoricalPoints(component, window.handle, size.ptr, points.ptr) != 0) return@memScoped []
        val items = points.value ?: return@memScoped []
        List(size.value) { index -> items[index].snapshot() }
    }

    fun getTouchEventSourceType(pointId: Int): UInt? = memScoped {
        val source = alloc<UIntVar>()
        if (OH_NativeXComponent_GetTouchEventSourceType(component, pointId, source.ptr) != 0) null else source.value
    }

    fun getTouchPointToolType(index: UInt): UInt? = memScoped {
        val type = alloc<UIntVar>()
        if (OH_NativeXComponent_GetTouchPointToolType(component, index, type.ptr) != 0) null else type.value
    }

    fun getTouchPointTiltX(index: UInt): Float? = memScoped {
        val value = alloc<FloatVar>()
        if (OH_NativeXComponent_GetTouchPointTiltX(component, index, value.ptr) != 0) null else value.value
    }

    fun getTouchPointTiltY(index: UInt): Float? = memScoped {
        val value = alloc<FloatVar>()
        if (OH_NativeXComponent_GetTouchPointTiltY(component, index, value.ptr) != 0) null else value.value
    }

    fun getTouchPointWindowX(index: UInt): Float? = memScoped {
        val value = alloc<FloatVar>()
        if (OH_NativeXComponent_GetTouchPointWindowX(component, index, value.ptr) != 0) null else value.value
    }

    fun getTouchPointWindowY(index: UInt): Float? = memScoped {
        val value = alloc<FloatVar>()
        if (OH_NativeXComponent_GetTouchPointWindowY(component, index, value.ptr) != 0) null else value.value
    }

    fun getTouchPointDisplayX(index: UInt): Float? = memScoped {
        val value = alloc<FloatVar>()
        if (OH_NativeXComponent_GetTouchPointDisplayX(component, index, value.ptr) != 0) null else value.value
    }

    fun getTouchPointDisplayY(index: UInt): Float? = memScoped {
        val value = alloc<FloatVar>()
        if (OH_NativeXComponent_GetTouchPointDisplayY(component, index, value.ptr) != 0) null else value.value
    }

    fun getMouseModifierKeys(): ULong? = memScoped {
        val info = alloc<CPointerVar<HarmonyExtraMouseEventInfoType>>()
        if (OH_NativeXComponent_GetExtraMouseEventInfo(component, info.ptr) != 0) return@memScoped null
        val extra = info.value ?: return@memScoped null
        val keys = alloc<ULongVar>()
        if (OH_NativeXComponent_GetMouseEventModifierKeyStates(extra, keys.ptr) != 0) null else keys.value
    }

    fun setExpectedFrameRateRange(min: Int, max: Int, expected: Int): Int = memScoped {
        val range = alloc<OH_NativeXComponent_ExpectedRateRange>()
        range.min = min
        range.max = max
        range.expected = expected
        OH_NativeXComponent_SetExpectedFrameRateRange(component, range.ptr)
    }

    fun setNeedSoftKeyboard(needSoftKeyboard: Boolean): Int = OH_NativeXComponent_SetNeedSoftKeyboard(component, needSoftKeyboard)

    fun attachNativeRootNode(nodeAddress: Long): Int =
        OH_NativeXComponent_AttachNativeRootNode(component, requireNotNull(nodeAddress.toCPointer<HarmonyArkUINodeType>()))

    fun detachNativeRootNode(nodeAddress: Long): Int =
        OH_NativeXComponent_DetachNativeRootNode(component, requireNotNull(nodeAddress.toCPointer<HarmonyArkUINodeType>()))

    fun getNativeAccessibilityProvider(): Long? = memScoped {
        val provider = alloc<CPointerVar<HarmonyAccessibilityProviderType>>()
        if (OH_NativeXComponent_GetNativeAccessibilityProvider(component, provider.ptr) != 0) null else provider.value?.rawValue?.toLong()
    }

    fun registerKeyEventCallback(callback: () -> Unit): Int {
        extras().key = callback
        return OH_NativeXComponent_RegisterKeyEventCallback(component, keyListener)
    }

    fun registerFocusEventCallback(callback: () -> Unit): Int {
        extras().focus = callback
        return OH_NativeXComponent_RegisterFocusEventCallback(component, focusListener)
    }

    fun registerMouseEventCallback(mouse: (HarmonySurfaceWindow) -> Unit, hover: (Boolean) -> Unit): Int {
        val current = extras()
        current.mouse = mouse
        current.hover = hover
        return OH_NativeXComponent_RegisterMouseEventCallback(component, mouseCallbacks.ptr)
    }

    fun registerSurfaceShowCallback(callback: () -> Unit): Int {
        extras().show = callback
        return OH_NativeXComponent_RegisterSurfaceShowCallback(component, showListener)
    }

    fun registerSurfaceHideCallback(callback: () -> Unit): Int {
        extras().hide = callback
        return OH_NativeXComponent_RegisterSurfaceHideCallback(component, hideListener)
    }

    fun registerOnFrameCallback(callback: (Long, Long) -> Unit): Int {
        extras().frame = callback
        return OH_NativeXComponent_RegisterOnFrameCallback(component, frameListener)
    }

    fun unregisterOnFrameCallback(): Int {
        val status = OH_NativeXComponent_UnregisterOnFrameCallback(component)
        if (status == 0) extras[component]?.frame = null
        return status
    }

    /** The event address is borrowed for the duration of the callback. */
    fun registerUIInputEventCallback(type: UInt, callback: (Long?, UInt) -> Unit): Int {
        val status = OH_NativeXComponent_RegisterUIInputEventCallback(component, inputListener, type)
        if (status == 0) extras().input[type] = callback
        return status
    }

    /** The event address is borrowed for the duration of the callback. */
    fun registerOnTouchInterceptCallback(callback: (Long?) -> UInt): Int {
        val status = OH_NativeXComponent_RegisterOnTouchInterceptCallback(component, interceptListener)
        if (status == 0) extras().intercept = callback
        return status
    }

    private fun extras(): Extras = extras.getOrPut(component, ::Extras)

    fun observe(
        created: (HarmonySurfaceWindow) -> Unit,
        changed: (HarmonySurfaceSize) -> Unit,
        destroyed: () -> Unit,
        touch: (HarmonyTouchEvent) -> Unit,
    ): AutoCloseable {
        check(component !in observers) { "XComponent '$id' already has an observer" }
        val observer = Observer(this, created, changed, destroyed, touch)
        observers[component] = observer
        try { check(OH_NativeXComponent_RegisterCallback(component, callbacks.ptr) == 0) }
        catch (failure: Throwable) {
            observers.remove(component)
            throw failure
        }
        return AutoCloseable {
            if (observers[component] === observer) observers.remove(component)
        }
    }

    fun observeKeyboard(key: (HarmonyKeyEvent) -> Boolean, blur: () -> Unit): AutoCloseable {
        check(component !in keyboards) { "XComponent '$id' already has a keyboard observer" }
        val observer = KeyboardObserver(this, key, blur)
        keyboards[component] = observer
        try {
            check(OH_NativeXComponent_RegisterKeyEventCallbackWithResult(component, keyCallback) == 0) {
                "Could not register the XComponent keyboard handler"
            }
            check(OH_NativeXComponent_RegisterBlurEventCallback(component, blurCallback) == 0) {
                "Could not register the XComponent blur handler"
            }
        }
        catch (failure: Throwable) {
            keyboards.remove(component)
            throw failure
        }
        return AutoCloseable {
            if (keyboards[component] === observer) keyboards.remove(component)
        }
    }

    private class Extras {
        var key: (() -> Unit)? = null
        var focus: (() -> Unit)? = null
        var mouse: ((HarmonySurfaceWindow) -> Unit)? = null
        var hover: ((Boolean) -> Unit)? = null
        var show: (() -> Unit)? = null
        var hide: (() -> Unit)? = null
        var frame: ((Long, Long) -> Unit)? = null
        val input = mutableMapOf<UInt, (Long?, UInt) -> Unit>()
        var intercept: ((Long?) -> UInt)? = null
    }

    private class Observer(
        val component: HarmonyXComponent,
        private val created: (HarmonySurfaceWindow) -> Unit,
        val changed: (HarmonySurfaceSize) -> Unit,
        val destroyed: () -> Unit,
        private val touch: (HarmonyTouchEvent) -> Unit,
    ) {
        private val activeTouches = mutableMapOf<Int, HarmonyTouchPoint>()

        fun attach(window: HarmonySurfaceWindow) {
            activeTouches.clear()
            created(window)
        }

        fun dispatchTouch(event: OH_NativeXComponent_TouchEvent, action: HarmonyTouchAction) {
            val timeMillis = event.timeStamp / 1_000_000
            if (action == HarmonyTouchAction.Cancel) {
                activeTouches.clear()
                touch(HarmonyTouchEvent(action, [], timeMillis))
                return
            }

            val id = event.id
            if (action == HarmonyTouchAction.Release && id !in activeTouches) return
            val changedPoint = HarmonyTouchPoint(id, event.x, event.y, action != HarmonyTouchAction.Release, event.force)
            if (action == HarmonyTouchAction.Release) activeTouches.remove(id)
            else if (action == HarmonyTouchAction.Press || id in activeTouches) activeTouches[id] = changedPoint
            if (action == HarmonyTouchAction.Move && activeTouches.isEmpty()) return

            // XComponent's isPressed is false on MOVE. Only DOWN and UP change which contacts are held.
            val count = minOf(event.numPoints, OH_NATIVE_XCOMPONENT_MAX_TOUCH_POINTS_NUMBER.toUInt()).toInt()
            for (index in 0 ..< count) {
                val point = event.touchPoints[index]
                val pointId = point.id
                if (pointId != id && pointId in activeTouches) {
                    activeTouches[pointId] = HarmonyTouchPoint(pointId, point.x, point.y, true, point.force)
                }
            }

            val points = if (action == HarmonyTouchAction.Release) activeTouches.values + changedPoint
            else activeTouches.values.toList()
            touch(HarmonyTouchEvent(action, points, timeMillis))
        }
    }

    private class KeyboardObserver(
        val component: HarmonyXComponent,
        val key: (HarmonyKeyEvent) -> Boolean,
        val blur: () -> Unit,
    )

    companion object {
        private const val DEFAULT_HIT_TEST_MODE = 0U

        val ExportName: String get() = checkNotNull(OH_NATIVE_XCOMPONENT_OBJ).toKString()

        fun fromNative(handle: COpaquePointer): HarmonyXComponent = HarmonyXComponent(handle.reinterpret())

        private val observers = mutableMapOf<HarmonyXComponentHandle, Observer>()

        private val keyboards = mutableMapOf<HarmonyXComponentHandle, KeyboardObserver>()

        private val callbacks by lazy {
            nativeHeap.alloc<OH_NativeXComponent_Callback>().apply {
                OnSurfaceCreated = staticCFunction { component, window -> surfaceCreated(component, window) }
                OnSurfaceChanged = staticCFunction { component, window -> surfaceChanged(component, window) }
                OnSurfaceDestroyed = staticCFunction { component, _ -> surfaceDestroyed(component) }
                DispatchTouchEvent = staticCFunction { component, window -> touchSurface(component, window) }
            }
        }

        private val keyCallback = staticCFunction { component: HarmonyXComponentHandle?, window: COpaquePointer? ->
            dispatchKey(component, window)
        }

        private val blurCallback = staticCFunction { component: HarmonyXComponentHandle?, window: COpaquePointer? ->
            dispatchBlur(component, window)
        }

        private val extras = mutableMapOf<HarmonyXComponentHandle, Extras>()

        private val keyListener = staticCFunction { component: HarmonyXComponentHandle?, _: COpaquePointer? ->
            invoke(component) { it.key?.invoke() }
        }

        private val focusListener = staticCFunction { component: HarmonyXComponentHandle?, _: COpaquePointer? ->
            invoke(component) { it.focus?.invoke() }
        }

        private val mouseCallbacks by lazy {
            nativeHeap.alloc<OH_NativeXComponent_MouseEvent_Callback>().apply {
                DispatchMouseEvent = staticCFunction { component: HarmonyXComponentHandle?, window: COpaquePointer? ->
                    if (window != null) invoke(component) { it.mouse?.invoke(HarmonySurfaceWindow(window)) }
                }
                DispatchHoverEvent = staticCFunction { component: HarmonyXComponentHandle?, hover: Boolean ->
                    invoke(component) { it.hover?.invoke(hover) }
                }
            }
        }

        private val showListener = staticCFunction { component: HarmonyXComponentHandle?, _: COpaquePointer? ->
            invoke(component) { it.show?.invoke() }
        }

        private val hideListener = staticCFunction { component: HarmonyXComponentHandle?, _: COpaquePointer? ->
            invoke(component) { it.hide?.invoke() }
        }

        private val frameListener = staticCFunction { component: HarmonyXComponentHandle?, timestamp: ULong, targetTimestamp: ULong ->
            invoke(component) { it.frame?.invoke(timestamp.toLong(), targetTimestamp.toLong()) }
        }

        private val inputListener = staticCFunction { component: HarmonyXComponentHandle?, event: CPointer<HarmonyArkUIInputEventType>?, type: UInt ->
            invoke(component) { it.input[type]?.invoke(event?.rawValue?.toLong(), type) }
        }

        private val interceptListener = staticCFunction { component: HarmonyXComponentHandle?, event: CPointer<HarmonyArkUIInputEventType>? ->
            val observer = extras[component]?.intercept ?: return@staticCFunction DEFAULT_HIT_TEST_MODE
            guarded(DEFAULT_HIT_TEST_MODE) { observer(event?.rawValue?.toLong()) }
        }

        private fun invoke(component: HarmonyXComponentHandle?, block: (Extras) -> Unit) {
            guarded(Unit) { extras[component]?.let(block) }
        }

        fun fromNativeRootNode(nodeAddress: Long): HarmonyXComponent? =
            OH_NativeXComponent_GetNativeXComponent(requireNotNull(nodeAddress.toCPointer<HarmonyArkUINodeType>()))?.let { HarmonyXComponent(it) }

        private fun dispatchKey(component: HarmonyXComponentHandle?, window: COpaquePointer?): Boolean = guarded(false) {
            keyboards[component]?.let { observer -> observer.component.keyEvent()?.let(observer.key) } == true
        }

        private fun dispatchBlur(component: HarmonyXComponentHandle?, window: COpaquePointer?): Unit = guarded(Unit) {
            keyboards[component]?.blur?.invoke()
        }

        private fun surfaceCreated(component: HarmonyXComponentHandle?, window: COpaquePointer?) = guarded(Unit) {
            if (window != null) observers[component]?.attach(HarmonySurfaceWindow(window))
        }

        private fun surfaceChanged(component: HarmonyXComponentHandle?, window: COpaquePointer?) = guarded(Unit) {
            if (window != null) observers[component]?.let { it.changed(it.component.size(HarmonySurfaceWindow(window))) }
        }

        private fun surfaceDestroyed(component: HarmonyXComponentHandle?) = guarded(Unit) {
            try { observers.remove(component)?.destroyed?.invoke() }
            finally {
                extras.remove(component)
                keyboards.remove(component)
            }
        }

        private fun touchSurface(component: HarmonyXComponentHandle?, window: COpaquePointer?) = guarded(Unit) {
            val observer = observers[component] ?: return@guarded
            memScoped {
                val touch = alloc<OH_NativeXComponent_TouchEvent>()
                check(OH_NativeXComponent_GetTouchEvent(component, window, touch.ptr) == 0)
                val action = when (touch.type) {
                    OH_NATIVEXCOMPONENT_DOWN -> HarmonyTouchAction.Press
                    OH_NATIVEXCOMPONENT_UP -> HarmonyTouchAction.Release
                    OH_NATIVEXCOMPONENT_MOVE -> HarmonyTouchAction.Move
                    OH_NATIVEXCOMPONENT_CANCEL -> HarmonyTouchAction.Cancel
                    else -> return@memScoped
                }
                observer.dispatchTouch(touch, action)
            }
        }

        private inline fun <T> guarded(fallback: T, block: () -> T): T = try { block() }
        catch (failure: Throwable) {
            HarmonyLog.error("HarmonyXComponent", failure.stackTraceToString())
            fallback
        }
    }

    override fun equals(other: Any?): Boolean = other is HarmonyXComponent && component == other.component

    override fun hashCode(): Int = component.hashCode()
}

private fun OH_NativeXComponent_HistoricalPoint.snapshot() = HarmonyHistoricalPoint(id, x, y, screenX, screenY, force, timeStamp / 1_000_000)
