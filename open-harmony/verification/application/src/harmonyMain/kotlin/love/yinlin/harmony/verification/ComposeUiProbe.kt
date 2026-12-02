@file:OptIn(
    androidx.compose.ui.InternalComposeUiApi::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
    kotlin.experimental.ExperimentalNativeApi::class,
)

package love.yinlin.harmony.verification

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.HarmonyComposeScene
import androidx.compose.ui.scene.ComposeScenePointer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import cnames.structs.OH_NativeXComponent
import kotlinx.cinterop.*
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.impl.use
import org.jetbrains.skiko.HarmonySkiaSurface
import platform.harmony.napi.*
import platform.harmony.posix.getpid
import platform.harmony.ui.*
import kotlin.native.CName

private const val INITIAL = 0xFF10243C.toInt()
private const val UPDATED = 0xFF137B70.toInt()
private const val LOG_TAG = "RachelOhosProbe"

private val surfaces = mutableMapOf<CPointer<OH_NativeXComponent>, HarmonyComposeScene>()
private var isForeground = false
private val callbacks by lazy {
    nativeHeap.alloc<OH_NativeXComponent_Callback>().apply {
        OnSurfaceCreated = staticCFunction(::surfaceCreated)
        OnSurfaceChanged = staticCFunction(::surfaceChanged)
        OnSurfaceDestroyed = staticCFunction(::surfaceDestroyed)
        DispatchTouchEvent = staticCFunction(::dispatchTouch)
    }
}

@CName("rachel_ohos_register_compose_probe")
fun registerComposeProbe(env: napi_env?, exports: napi_value?): Boolean = guarded {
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

@CName("rachel_ohos_set_compose_foreground")
fun setComposeForeground(foreground: Boolean): Boolean = guarded {
    isForeground = foreground
    surfaces.values.forEach { it.setForeground(foreground) }
    if (foreground) OH_LOG_Print(LOG_APP, LOG_INFO, 0u, LOG_TAG, "%{public}s", "PASS ability pid=${getpid()} event=foreground")
}

private fun surfaceCreated(component: CPointer<OH_NativeXComponent>?, window: COpaquePointer?) {
    guarded {
        val key = checkNotNull(component)
        surfaces.remove(key)?.close()
        val density = memScoped {
            val value = alloc<FloatVar>()
            if (OH_NativeDisplayManager_GetDefaultDisplayVirtualPixelRatio(value.ptr) == DISPLAY_MANAGER_OK &&
                value.value.isFinite() && value.value > 0f) value.value else 1f
        }
        val surface = HarmonySkiaSurface.attach(checkNotNull(window).reinterpret(), density)
        val witness = FrameWitness(surface)
        val scene = try { HarmonyComposeScene(surface, witness::drawn, witness::presented, isForeground) }
        catch (failure: Throwable) {
            surface.close()
            throw failure
        }
        try {
            scene.setContent { ComposeProbePage() }
            resizeSurface(scene, key, window)
            surfaces[key] = scene
        }
        catch (failure: Throwable) {
            scene.close()
            throw failure
        }
    }
}

private fun surfaceChanged(component: CPointer<OH_NativeXComponent>?, window: COpaquePointer?) {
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
private fun surfaceDestroyed(component: CPointer<OH_NativeXComponent>?, window: COpaquePointer?) {
    guarded { surfaces.remove(component)?.close() }
}

private fun dispatchTouch(component: CPointer<OH_NativeXComponent>?, window: COpaquePointer?) {
    guarded {
        val scene = surfaces[component] ?: return@guarded
        memScoped {
            val touch = alloc<OH_NativeXComponent_TouchEvent>()
            check(OH_NativeXComponent_GetTouchEvent(component, window, touch.ptr) == 0)
            val type = when (touch.type) {
                OH_NATIVEXCOMPONENT_DOWN -> PointerEventType.Press
                OH_NATIVEXCOMPONENT_UP -> PointerEventType.Release
                OH_NATIVEXCOMPONENT_MOVE -> PointerEventType.Move
                OH_NATIVEXCOMPONENT_CANCEL -> {
                    scene.cancelTouch()
                    return@memScoped
                }
                else -> return@memScoped
            }
            val points = buildList {
                for (index in 0 ..< minOf(touch.numPoints.toInt(), OH_NATIVE_XCOMPONENT_MAX_TOUCH_POINTS_NUMBER)) {
                    val point = touch.touchPoints[index]
                    val pressed = if (point.id == touch.id && type != PointerEventType.Move) type == PointerEventType.Press else point.isPressed
                    add(ComposeScenePointer(PointerId(point.id.toLong()), Offset(point.x, point.y), pressed, PointerType.Touch, point.force))
                }
                if (type != PointerEventType.Move && none { it.id.value == touch.id.toLong() }) {
                    add(ComposeScenePointer(PointerId(touch.id.toLong()), Offset(touch.x, touch.y), type == PointerEventType.Press, PointerType.Touch, touch.force))
                }
            }
            scene.sendTouch(type, points, touch.timeStamp / 1_000_000)
        }
    }
}

private inline fun guarded(block: () -> Unit): Boolean = try {
    block()
    true
}
catch (failure: Throwable) {
    OH_LOG_Print(LOG_APP, LOG_ERROR, 0u, LOG_TAG, "%{public}s", "FAIL pid=${getpid()} Compose UI ${failure.stackTraceToString()}")
    false
}

@Composable
private fun ComposeProbePage() {
    var taps by remember { mutableIntStateOf(0) }
    val count = taps
    val text = rememberTextMeasurer()
    Layout(
        modifier = Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.any { it.changedToUp() }) {
                        event.changes.forEach { it.consume() }
                        taps++
                    }
                }
            }
        }.drawBehind {
            drawRect(Color(if (count == 0) INITIAL else UPDATED))
            val label = text.measure("Compose UI · 鸿蒙\n触摸次数  $count", TextStyle(color = Color.White, fontSize = 24.sp))
            drawText(label, topLeft = Offset((size.width - label.size.width) / 2f, (size.height - label.size.height) / 2f))
        },
        content = {},
    ) { _, constraints -> layout(constraints.maxWidth, constraints.maxHeight) {} }
}

private class FrameWitness(private val surface: HarmonySkiaSurface) {
    private var phase = 0
    private var drawnPhase: String? = null

    fun drawn(canvas: Canvas) {
        if (phase >= 2) return
        Bitmap().use { pixel ->
            check(pixel.allocN32Pixels(1, 1) && canvas.readPixels(pixel, 0, 0))
            val color = pixel.getColor(0, 0)
            drawnPhase = when {
                phase == 0 && color == INITIAL -> "initial"
                phase == 1 && color == UPDATED -> "updated"
                else -> null
            }
        }
    }

    fun presented() {
        val message = drawnPhase ?: return
        drawnPhase = null
        phase++
        val backend = surface.renderApi.name
        val details = surface.vulkanFallbackReason?.let { " vulkanFallback=$it" }.orEmpty()
        OH_LOG_Print(LOG_APP, LOG_INFO, 0u, LOG_TAG, "%{public}s",
            "PASS compose-ui pid=${getpid()} frame=$message surface=XComponent backend=$backend$details")
    }
}
