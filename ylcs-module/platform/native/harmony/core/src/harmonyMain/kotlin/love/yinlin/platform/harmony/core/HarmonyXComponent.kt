@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.ui.*

class HarmonyXComponent private constructor(private val component: HarmonyXComponentHandle) {
    val id: String = memScoped {
        val buffer = allocArray<ByteVar>(OH_XCOMPONENT_ID_LEN_MAX.toInt() + 1)
        val size = alloc<ULongVar> { value = OH_XCOMPONENT_ID_LEN_MAX.toULong() + 1UL }
        check(OH_NativeXComponent_GetXComponentId(component, buffer, size.ptr) == 0)
        buffer.toKString()
    }

    @ExperimentalForeignApi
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
        val created: (HarmonySurfaceWindow) -> Unit,
        val changed: (HarmonySurfaceSize) -> Unit,
        val destroyed: () -> Unit,
        val touch: (HarmonyTouchEvent) -> Unit,
    )

    companion object {
        val ExportName: String get() = checkNotNull(OH_NATIVE_XCOMPONENT_OBJ).toKString()

        @ExperimentalForeignApi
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
            if (window != null) observers[component]?.created?.invoke(HarmonySurfaceWindow(window))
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
                val points = buildList {
                    if (action != HarmonyTouchAction.Cancel) {
                        for (index in 0 ..< minOf(touch.numPoints.toInt(), OH_NATIVE_XCOMPONENT_MAX_TOUCH_POINTS_NUMBER)) {
                            val point = touch.touchPoints[index]
                            val pressed = if (point.id == touch.id && action != HarmonyTouchAction.Move) action == HarmonyTouchAction.Press else point.isPressed
                            add(HarmonyTouchPoint(point.id, point.x, point.y, pressed, point.force))
                        }
                        if (action != HarmonyTouchAction.Move && none { it.id == touch.id }) {
                            add(HarmonyTouchPoint(touch.id, touch.x, touch.y, action == HarmonyTouchAction.Press, touch.force))
                        }
                    }
                }
                observer.touch(HarmonyTouchEvent(action, points, touch.timeStamp / 1_000_000))
            }
        }

        private inline fun guarded(block: () -> Unit) {
            try { block() }
            catch (failure: Throwable) {
                OH_LOG_Print(LOG_APP, LOG_ERROR, 0u, "HarmonyXComponent", "%{public}s", failure.stackTraceToString())
            }
        }
    }

    override fun equals(other: Any?): Boolean = other is HarmonyXComponent && component == other.component

    override fun hashCode(): Int = component.hashCode()
}
