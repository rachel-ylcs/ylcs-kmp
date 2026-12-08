@file:OptIn(
    androidx.compose.ui.InternalComposeUiApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
    kotlinx.coroutines.InternalCoroutinesApi::class,
    org.jetbrains.skiko.InternalSkikoApi::class,
)

package love.yinlin.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.HarmonyComposeScene
import androidx.compose.ui.scene.ComposeScenePointer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import kotlinx.cinterop.*
import kotlinx.coroutines.initializeHarmonyMainDispatcher
import kotlinx.coroutines.DisposableHandle
import love.yinlin.compose.window.HarmonyWindowOrientation
import love.yinlin.compose.window.harmonyWindowOrientations
import love.yinlin.foundation.PlatformContextProvider
import org.jetbrains.skiko.HarmonySkiaSurface
import platform.harmony.napi.*
import platform.harmony.ui.*

/** Embeds Compose in an ArkTS-owned XComponent. Use one host per UI owner, on the ArkTS main thread. */
class HarmonyComposeSurface(
    private val context: () -> PlatformContextProvider,
    private val transparent: Boolean,
    private val onFramePresented: (() -> Unit)? = null,
    private val content: @Composable () -> Unit,
) : AutoCloseable {
    constructor(context: () -> PlatformContextProvider, content: @Composable () -> Unit) : this(context, false, content = content)
    private val scenes = mutableMapOf<HarmonyXComponentHandle, HarmonyComposeScene>()
    private val memoryCallbacks = mutableSetOf<() -> Unit>()
    private var foreground = false
    private var windowId = 0
    private var viewport = IntOffset.Zero
    private var orientationOwner: PlatformContextProvider? = null
    private var windowOrientation: HarmonyWindowOrientation? = null
    private var closed = false

    /** Call from native module initialization, including initialization by XComponent. */
    fun register(env: napi_env?, exports: napi_value?) = register(env, exports) { this }

    /** Route the XComponent to its owning surface using the ArkTS component ID. */
    fun register(env: napi_env?, exports: napi_value?, resolve: (String) -> HarmonyComposeSurface?) = memScoped {
        check(!closed)
        check(initializeHarmonyMainDispatcher(env))
        val hasComponent = alloc<BooleanVar>()
        check(napi_has_named_property(env, exports, OH_NATIVE_XCOMPONENT_OBJ, hasComponent.ptr) == napi_ok)
        if (hasComponent.value) {
            val value = alloc<napi_valueVar>()
            val pointer = alloc<COpaquePointerVar>()
            check(napi_get_named_property(env, exports, OH_NATIVE_XCOMPONENT_OBJ, value.ptr) == napi_ok)
            check(napi_unwrap(env, value.value, pointer.ptr) == napi_ok)
            val component: HarmonyXComponentHandle = checkNotNull(pointer.value).reinterpret()
            val id = allocArray<ByteVar>(OH_XCOMPONENT_ID_LEN_MAX.toInt() + 1)
            val size = alloc<ULongVar> { this.value = OH_XCOMPONENT_ID_LEN_MAX.toULong() + 1UL }
            check(OH_NativeXComponent_GetXComponentId(component, id, size.ptr) == 0)
            val surface = resolve(id.toKString()) ?: return@memScoped
            val previous = hosts[component]
            check(previous == null || previous === surface) { "The XComponent already has a Compose host" }
            check(OH_NativeXComponent_RegisterCallback(component, callbacks.ptr) == 0)
            hosts[component] = surface
        }
    }

    fun setForeground(value: Boolean) {
        foreground = value
        scenes.values.forEach { it.setForeground(value) }
    }

    fun setWindowViewport(id: Int, offset: IntOffset) {
        windowId = id
        viewport = offset
        scenes.values.forEach { it.setWindowViewport(id, offset) }
    }

    /** Free-form hosts can bind orientation access for the same provider used by the composition. */
    fun bindWindowOrientation(orientation: HarmonyWindowOrientation?) {
        val owner = if (orientation == null) null else context()
        orientationOwner?.let {
            if (harmonyWindowOrientations[it] === windowOrientation) harmonyWindowOrientations.remove(it)
        }
        orientationOwner = owner
        windowOrientation = orientation
        if (owner != null && orientation != null) harmonyWindowOrientations[owner] = orientation
    }

    fun dispatchBack(): Boolean = scenes.values.singleOrNull()?.dispatchSystemBack() == true

    /** Routes a host drop in surface-local pixels. File paths must be readable by the process. */
    fun dispatchDrop(position: Offset, text: String?, files: List<String>): Boolean =
        scenes.values.singleOrNull()?.dispatchDrop(position, DragAndDropTransferData(text, files)) == true

    fun notifyMemoryPressure() {
        memoryCallbacks.toList().forEach { guarded(it) }
    }

    private fun observeMemoryPressure(callback: () -> Unit): DisposableHandle {
        memoryCallbacks += callback
        return DisposableHandle { memoryCallbacks -= callback }
    }

    /** Disposes current compositions while keeping registration for the current native module. */
    fun clearContent() {
        val active = scenes.values.toList()
        scenes.clear()
        active.forEach { guarded(it::close) }
        memoryCallbacks.clear()
    }

    override fun close() {
        if (closed) return
        closed = true
        hosts.entries.removeAll { it.value === this }
        clearContent()
        bindWindowOrientation(null)
    }

    private fun attach(component: HarmonyXComponentHandle, window: COpaquePointer?) {
        scenes.remove(component)?.close()
        val provider = context()
        val density = memScoped {
            val value = alloc<FloatVar>()
            if (OH_NativeDisplayManager_GetDefaultDisplayVirtualPixelRatio(value.ptr) == DISPLAY_MANAGER_OK &&
                value.value.isFinite() && value.value > 0f) value.value else 1f
        }
        val surface = HarmonySkiaSurface.attach(checkNotNull(window).reinterpret(), density, transparent = transparent)
        val scene = try {
            HarmonyComposeScene(surface, onFramePresented = onFramePresented, initiallyForeground = foreground, transparent = transparent)
        }
        catch (failure: Throwable) {
            surface.close()
            throw failure
        }
        try {
            scene.setWindowViewport(windowId, viewport)
            scene.setContent {
                CompositionLocalProvider(
                    LocalPlatformContext provides provider,
                    LocalHarmonyMemoryPressure provides ::observeMemoryPressure,
                    content = content,
                )
            }
            resize(scene, component, window)
            scene.bindHardwareKeyboard(component)
            scenes[component] = scene
        }
        catch (failure: Throwable) {
            scene.close()
            throw failure
        }
    }

    private companion object {
        val hosts = mutableMapOf<HarmonyXComponentHandle, HarmonyComposeSurface>()
        val callbacks by lazy {
            nativeHeap.alloc<OH_NativeXComponent_Callback>().apply {
                OnSurfaceCreated = staticCFunction { component, window -> HarmonyComposeSurface.createSurface(component, window) }
                OnSurfaceChanged = staticCFunction { component, window -> HarmonyComposeSurface.changeSurface(component, window) }
                OnSurfaceDestroyed = staticCFunction { component, window -> HarmonyComposeSurface.destroySurface(component, window) }
                DispatchTouchEvent = staticCFunction { component, window -> HarmonyComposeSurface.touchSurface(component, window) }
            }
        }

        fun createSurface(component: HarmonyXComponentHandle?, window: COpaquePointer?) {
            guarded { if (component != null) hosts[component]?.attach(component, window) }
        }

        fun changeSurface(component: HarmonyXComponentHandle?, window: COpaquePointer?) {
            guarded {
                if (component != null) hosts[component]?.scenes?.get(component)?.let { resize(it, component, window) }
            }
        }

        @Suppress("UNUSED_PARAMETER")
        fun destroySurface(component: HarmonyXComponentHandle?, window: COpaquePointer?) {
            guarded { hosts.remove(component)?.scenes?.remove(component)?.close() }
        }

        fun resize(scene: HarmonyComposeScene, component: HarmonyXComponentHandle, window: COpaquePointer?) = memScoped {
            val width = alloc<ULongVar>()
            val height = alloc<ULongVar>()
            check(OH_NativeXComponent_GetXComponentSize(component, window, width.ptr, height.ptr) == 0)
            check(width.value <= Int.MAX_VALUE.toULong() && height.value <= Int.MAX_VALUE.toULong())
            scene.resize(width.value.toInt(), height.value.toInt())
        }

        private fun touchSurface(component: HarmonyXComponentHandle?, window: COpaquePointer?) {
            guarded {
                val scene = hosts[component]?.scenes?.get(component) ?: return@guarded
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

        inline fun guarded(block: () -> Unit) {
            try {
                block()
            }
            catch (failure: Throwable) {
                OH_LOG_Print(LOG_APP, LOG_ERROR, 0u, "RachelComposeSurface", "%{public}s", failure.stackTraceToString())
            }
        }
    }
}
