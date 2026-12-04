package love.yinlin.harmony.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.HarmonyComposeScene
import androidx.compose.ui.scene.ComposeScenePointer
import androidx.compose.ui.unit.IntOffset
import cnames.structs.OH_NativeXComponent
import kotlinx.cinterop.*
import kotlinx.coroutines.initializeHarmonyMainDispatcher
import org.jetbrains.skiko.HarmonySkiaSurface
import platform.harmony.napi.*
import platform.harmony.posix.getpid
import platform.harmony.ui.*
import kotlin.native.CName

private const val LOG_TAG = "RachelHarmonyExample"
private var foreground = false
private var windowId = 0
private var viewport = IntOffset.Zero
private val surfaces = mutableMapOf<CPointer<OH_NativeXComponent>, HarmonyComposeScene>()
private val callbacks by lazy {
    nativeHeap.alloc<OH_NativeXComponent_Callback>().apply {
        OnSurfaceCreated = staticCFunction(::createSurface)
        OnSurfaceChanged = staticCFunction(::changeSurface)
        OnSurfaceDestroyed = staticCFunction(::destroySurface)
        DispatchTouchEvent = staticCFunction(::touchSurface)
    }
}

@CName("rachel_example_initialize")
fun initialize(env: napi_env?, exports: napi_value?): Boolean = guarded {
    check(initializeHarmonyMainDispatcher(env))
    memScoped {
        val hasComponent = alloc<BooleanVar>()
        check(napi_has_named_property(env, exports, OH_NATIVE_XCOMPONENT_OBJ, hasComponent.ptr) == napi_ok)
        if (!hasComponent.value) return@memScoped
        val value = alloc<napi_valueVar>()
        val component = alloc<COpaquePointerVar>()
        check(napi_get_named_property(env, exports, OH_NATIVE_XCOMPONENT_OBJ, value.ptr) == napi_ok)
        check(napi_unwrap(env, value.value, component.ptr) == napi_ok)
        check(OH_NativeXComponent_RegisterCallback(checkNotNull(component.value).reinterpret(), callbacks.ptr) == 0)
    }
}

@CName("rachel_example_foreground")
fun setForeground(value: Boolean): Boolean = guarded {
    foreground = value
    surfaces.values.forEach { it.setForeground(value) }
}

@CName("rachel_example_viewport")
fun setViewport(id: Int, left: Int, top: Int): Boolean = guarded {
    windowId = id
    viewport = IntOffset(left, top)
    surfaces.values.forEach { it.setWindowViewport(id, viewport) }
}

@CName("rachel_example_back")
fun dispatchBack(): Boolean {
    var consumed = false
    return guarded { consumed = surfaces.values.singleOrNull()?.dispatchSystemBack() == true } && consumed
}

private fun createSurface(component: CPointer<OH_NativeXComponent>?, window: COpaquePointer?) {
    guarded {
        val key = checkNotNull(component)
        surfaces.remove(key)?.close()
        val density = memScoped {
            val value = alloc<FloatVar>()
            if (OH_NativeDisplayManager_GetDefaultDisplayVirtualPixelRatio(value.ptr) == DISPLAY_MANAGER_OK &&
                value.value.isFinite() && value.value > 0f) value.value else 1f
        }
        val surface = HarmonySkiaSurface.attach(checkNotNull(window).reinterpret(), density)
        val counter = Counter()
        var drawnCount = -1
        var button = IntOffset.Zero
        var lastFrame: String? = null
        val scene = try {
            HarmonyComposeScene(
                surface,
                onFramePresented = {
                    if (drawnCount >= 0 && button != IntOffset.Zero) {
                        val position = button + viewport
                        val frame = "PASS pid=${getpid()} count=$drawnCount backend=${surface.renderApi.name} button=${position.x},${position.y}"
                        if (frame != lastFrame) {
                            log(LOG_INFO, frame)
                            lastFrame = frame
                        }
                    }
                },
                initiallyForeground = foreground,
            )
        }
        catch (failure: Throwable) {
            surface.close()
            throw failure
        }
        try {
            scene.setWindowViewport(windowId, viewport)
            scene.setContent { CounterContent(counter, { drawnCount = it }, { button = it }) }
            resizeSurface(scene, key, window)
            scene.bindHardwareKeyboard(key)
            surfaces[key] = scene
        }
        catch (failure: Throwable) {
            scene.close()
            throw failure
        }
    }
}

private fun changeSurface(component: CPointer<OH_NativeXComponent>?, window: COpaquePointer?) {
    guarded { surfaces[component]?.let { resizeSurface(it, checkNotNull(component), window) } }
}

private fun resizeSurface(scene: HarmonyComposeScene, component: CPointer<OH_NativeXComponent>, window: COpaquePointer?) = memScoped {
    val width = alloc<ULongVar>()
    val height = alloc<ULongVar>()
    check(OH_NativeXComponent_GetXComponentSize(component, window, width.ptr, height.ptr) == 0)
    check(width.value <= 16384uL && height.value <= 16384uL)
    scene.resize(width.value.toInt(), height.value.toInt())
}

@Suppress("UNUSED_PARAMETER")
private fun destroySurface(component: CPointer<OH_NativeXComponent>?, window: COpaquePointer?) {
    guarded { surfaces.remove(component)?.close() }
}

private fun touchSurface(component: CPointer<OH_NativeXComponent>?, window: COpaquePointer?) {
    guarded {
        val scene = surfaces[component] ?: return@guarded
        memScoped {
            val touch = alloc<OH_NativeXComponent_TouchEvent>()
            check(OH_NativeXComponent_GetTouchEvent(component, window, touch.ptr) == 0)
            val event = when (touch.type) {
                OH_NATIVEXCOMPONENT_DOWN -> PointerEventType.Press
                OH_NATIVEXCOMPONENT_UP -> PointerEventType.Release
                OH_NATIVEXCOMPONENT_MOVE -> PointerEventType.Move
                OH_NATIVEXCOMPONENT_CANCEL -> {
                    scene.cancelTouch()
                    return@memScoped
                }
                else -> return@memScoped
            }
            val pointers = buildList {
                for (index in 0 ..< minOf(touch.numPoints.toInt(), OH_NATIVE_XCOMPONENT_MAX_TOUCH_POINTS_NUMBER)) {
                    val point = touch.touchPoints[index]
                    val pressed = if (point.id == touch.id && event != PointerEventType.Move) event == PointerEventType.Press else point.isPressed
                    add(ComposeScenePointer(PointerId(point.id.toLong()), Offset(point.x, point.y), pressed, PointerType.Touch, point.force))
                }
                if (event != PointerEventType.Move && none { it.id.value == touch.id.toLong() }) {
                    add(ComposeScenePointer(PointerId(touch.id.toLong()), Offset(touch.x, touch.y), event == PointerEventType.Press, PointerType.Touch, touch.force))
                }
            }
            scene.sendTouch(event, pointers, touch.timeStamp / 1_000_000)
        }
    }
}

private inline fun guarded(block: () -> Unit): Boolean = try {
    block()
    true
}
catch (failure: Throwable) {
    log(LOG_ERROR, "FAIL pid=${getpid()} ${failure.stackTraceToString()}")
    false
}

private fun log(level: LogLevel, message: String) {
    OH_LOG_Print(LOG_APP, level, 0u, LOG_TAG, "%{public}s", message)
}
