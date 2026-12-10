@file:OptIn(InternalComposeUiApi::class, ExperimentalForeignApi::class, InternalCoroutinesApi::class)
package love.yinlin.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.HarmonyComposeScene
import androidx.compose.ui.scene.ComposeScenePointer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import kotlinx.cinterop.*
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.InternalCoroutinesApi
import love.yinlin.compose.window.HarmonyWindowOrientation
import love.yinlin.compose.window.harmonyWindowOrientations
import love.yinlin.extension.catching
import love.yinlin.foundation.PlatformContextProvider
import love.yinlin.platform.harmony.core.HarmonyDisplayManager
import org.jetbrains.skiko.HarmonySkiaSurface
import love.yinlin.platform.harmony.core.HarmonySurfaceWindow
import love.yinlin.platform.harmony.core.HarmonyTouchAction
import love.yinlin.platform.harmony.core.HarmonyTouchEvent
import love.yinlin.platform.harmony.core.HarmonyXComponent
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi

class HarmonyComposeSurface(
    private val context: () -> PlatformContextProvider,
    private val transparent: Boolean,
    private val onFramePresented: (() -> Unit)? = null,
    private val content: @Composable () -> Unit,
) : AutoCloseable {
    constructor(context: () -> PlatformContextProvider, content: @Composable () -> Unit) : this(context, false, content = content)
    private val scenes = mutableMapOf<HarmonyXComponent, HarmonyComposeScene>()
    private val observations = mutableMapOf<HarmonyXComponent, AutoCloseable>()
    private val memoryCallbacks = mutableSetOf<() -> Unit>()
    private var foreground = false
    private var windowId = 0
    private var viewport = IntOffset.Zero
    private var orientationOwner: PlatformContextProvider? = null
    private var windowOrientation: HarmonyWindowOrientation? = null
    private var closed = false

    fun register(scope: HarmonyNapi, exports: ArkValue, resolve: (String) -> HarmonyComposeSurface? = { this }) {
        check(!closed)
        scope.runtime.initializeMainDispatcher()
        val name = HarmonyXComponent.ExportName
        if (!scope.has(exports, name)) return
        val component = HarmonyXComponent.fromNative(scope.unwrapNativeObject(scope.property(exports, name)))
        val surface = resolve(component.id) ?: return
        surface.observe(component)
    }

    private fun observe(component: HarmonyXComponent) {
        if (component in observations) return
        observations[component] = component.observe(
            created = { attach(component, it) },
            changed = { scenes[component]?.resize(it.width, it.height) },
            destroyed = {
                observations.remove(component)
                scenes.remove(component)?.close()
            },
            touch = { event -> scenes[component]?.let { sendTouch(it, event) } },
        )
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

    fun dispatchDrop(position: Offset, text: String?, files: List<String>): Boolean = scenes.values.singleOrNull()?.dispatchDrop(position, DragAndDropTransferData(text, files)) == true

    fun notifyMemoryPressure() {
        memoryCallbacks.toList().forEach { catching(it) }
    }

    private fun observeMemoryPressure(callback: () -> Unit): DisposableHandle {
        memoryCallbacks += callback
        return DisposableHandle { memoryCallbacks -= callback }
    }

    fun clearContent() {
        val active = scenes.values.toList()
        scenes.clear()
        active.forEach { catching(it::close) }
        memoryCallbacks.clear()
    }

    override fun close() {
        if (closed) return
        closed = true
        observations.values.forEach { it.close() }
        observations.clear()
        clearContent()
        bindWindowOrientation(null)
    }

    private fun attach(component: HarmonyXComponent, window: HarmonySurfaceWindow) {
        scenes.remove(component)?.close()
        val provider = context()

        val surface = window.withNativeHandle {
            HarmonySkiaSurface.attach(it.reinterpret(), HarmonyDisplayManager.GetDefaultDisplayVirtualPixelRatio(), transparent = transparent)
        }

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
                    LocalHarmonySurfaceId provides component.id,
                    LocalHarmonyMemoryPressure provides ::observeMemoryPressure,
                    content = content,
                )
            }
            val size = component.size(window)
            scene.resize(size.width, size.height)
            component.withNativeHandle { scene.bindHardwareKeyboard(it.reinterpret()) }
            scenes[component] = scene
        }
        catch (failure: Throwable) {
            scene.close()
            throw failure
        }
    }

    private fun sendTouch(scene: HarmonyComposeScene, touch: HarmonyTouchEvent) {
        val event = when (touch.action) {
            HarmonyTouchAction.Press -> PointerEventType.Press
            HarmonyTouchAction.Release -> PointerEventType.Release
            HarmonyTouchAction.Move -> PointerEventType.Move
            HarmonyTouchAction.Cancel -> {
                scene.cancelTouch()
                return
            }
        }
        val pointers = touch.points.map { point ->
            ComposeScenePointer(PointerId(point.id.toLong()), Offset(point.x, point.y), point.pressed, PointerType.Touch, point.pressure)
        }
        scene.sendTouch(event, pointers, touch.timeMillis)
    }
}
