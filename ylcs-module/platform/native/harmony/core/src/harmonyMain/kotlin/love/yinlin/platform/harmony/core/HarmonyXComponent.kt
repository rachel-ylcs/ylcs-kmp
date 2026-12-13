@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.ui.*
import kotlin.coroutines.cancellation.CancellationException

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

    companion object {
        val ExportName: String get() = checkNotNull(OH_NATIVE_XCOMPONENT_OBJ).toKString()

        fun fromNative(handle: COpaquePointer): HarmonyXComponent = HarmonyXComponent(handle.reinterpret())

        private val observers = mutableMapOf<HarmonyXComponentHandle, Observer>()

        private val callbacks by lazy {
            nativeHeap.alloc<OH_NativeXComponent_Callback>().apply {
                OnSurfaceCreated = staticCFunction { component, window -> surfaceCreated(component, window) }
                OnSurfaceChanged = staticCFunction { component, window -> surfaceChanged(component, window) }
                OnSurfaceDestroyed = staticCFunction { component, _ -> surfaceDestroyed(component) }
                DispatchTouchEvent = staticCFunction { component, window -> touchSurface(component, window) }
            }
        }

        private fun surfaceCreated(component: HarmonyXComponentHandle?, window: COpaquePointer?) = guarded {
            if (window != null) observers[component]?.attach(HarmonySurfaceWindow(window))
        }

        private fun surfaceChanged(component: HarmonyXComponentHandle?, window: COpaquePointer?) = guarded {
            if (window != null) observers[component]?.let { it.changed(it.component.size(HarmonySurfaceWindow(window))) }
        }

        private fun surfaceDestroyed(component: HarmonyXComponentHandle?) = guarded {
            observers.remove(component)?.destroyed?.invoke()
        }

        private fun touchSurface(component: HarmonyXComponentHandle?, window: COpaquePointer?) = guarded {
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

        private inline fun guarded(block: () -> Unit) {
            try { block() }
            catch (failure: CancellationException) { throw failure }
            catch (failure: Throwable) {
                HarmonyLog.error("HarmonyXComponent", failure.stackTraceToString())
            }
        }
    }

    override fun equals(other: Any?): Boolean = other is HarmonyXComponent && component == other.component

    override fun hashCode(): Int = component.hashCode()
}
