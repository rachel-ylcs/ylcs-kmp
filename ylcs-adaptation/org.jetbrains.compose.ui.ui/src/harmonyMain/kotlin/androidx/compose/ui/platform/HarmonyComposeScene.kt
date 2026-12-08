package androidx.compose.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.LocalSystemTheme
import androidx.compose.ui.asComposeSystemTheme
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isFinite
import androidx.compose.ui.graphics.SkiaCanvasHolder
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.scene.ComposeScenePointer
import androidx.compose.ui.scene.SingleComposeSceneRenderingScope
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.intl.isRtl
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.enableSavedStateHandles
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import org.jetbrains.skia.Canvas
import org.jetbrains.skiko.HarmonySkiaSurface
import org.jetbrains.skiko.InternalSkikoApi
import org.jetbrains.skiko.SkiaLayer
import org.jetbrains.skiko.SkikoRenderDelegate
import org.jetbrains.skiko.harmonySystemTheme
import platform.harmony.ui.HarmonyXComponentHandle

/** Hosts Compose on an attached XComponent surface. Call all operations on the UI thread. */
@InternalComposeUiApi
class HarmonyComposeScene(
    private val surface: HarmonySkiaSurface,
    private val onDrawn: ((Canvas) -> Unit)? = null,
    private val onFramePresented: (() -> Unit)? = null,
    initiallyForeground: Boolean = true,
    transparent: Boolean = false,
) : AutoCloseable {
    init { registerSkikoComposeImplementation() }

    private val layer = SkiaLayer()
    private val canvasHolder = SkiaCanvasHolder()
    private val info = WindowInfoImpl()
    private val owner = DefaultArchitectureComponentsOwner()
    private var backUnhandled = false
    private val backInput = DirectNavigationEventInput()
    private val navigationOwner = object : PlatformArchitectureComponentsOwner by owner, NavigationEventDispatcherOwner {
        override val navigationEventDispatcherOwner get() = this
        override val navigationEventDispatcher = NavigationEventDispatcher(onBackCompletedFallback = { backUnhandled = true })
    }
    private val insets = HarmonyWindowInsets()
    private val textInput = HarmonyTextInputService()
    private var windowId = 0
    private var viewportOffset = IntOffset.Zero
    private val rendering = SingleComposeSceneRenderingScope(::invalidate)
    private val recomposer = FrameRecomposer(Dispatchers.Main, ::invalidate)
    private val density = Density(surface.contentScale)
    private val context = object : PlatformContext.Empty() {
        override val windowInfo: WindowInfo get() = info
        override val architectureComponentsOwner: PlatformArchitectureComponentsOwner get() = navigationOwner
        override val windowInsets: PlatformWindowInsets get() = insets
        override val textInputService get() = textInput
        override suspend fun startInputMethod(request: PlatformTextInputMethodRequest): Nothing = textInput.startInputMethod(request)
        override val taskDispatchers: TaskDispatchers = object : TaskDispatchers {
            @Suppress("PropertyName")
            override val Default = Dispatchers.Default
            @Suppress("PropertyName")
            override val IO = Dispatchers.IO
        }
    }
    @Suppress("DEPRECATION")
    private val scene = CanvasLayersComposeScene(
        recomposer,
        density = density,
        layoutDirection = if (LocaleList.current[0].isRtl()) LayoutDirection.Rtl else LayoutDirection.Ltr,
        platformContext = context,
        invalidateLayout = rendering::onSceneInvalidation,
        invalidateDraw = rendering::onSceneInvalidation,
    )
    private var closed = false
    private val keyboard = HarmonyHardwareKeyboard { !closed && info.isWindowFocused && scene.sendKeyEvent(it) }

    init {
        owner.enableSavedStateHandles()
        navigationOwner.navigationEventDispatcher.addInput(backInput)
        layer.renderDelegate = SkikoRenderDelegate { canvas, _, _, nanoTime ->
            if (transparent) canvas.clear(org.jetbrains.skia.Color.TRANSPARENT)
            with(rendering) {
                canvasHolder.drawInto(canvas) { scene.render(recomposer, this@drawInto, nanoTime) }
            }
            onDrawn?.invoke(canvas)
        }
        layer.onFramePresented = onFramePresented
        layer.attachTo(surface)
        setForeground(initiallyForeground)
    }

    fun setForeground(foreground: Boolean) {
        if (closed) return
        info.isWindowFocused = foreground
        textInput.updateWindow(windowId, foreground)
        owner.setLifecycleState(if (foreground) Lifecycle.State.RESUMED else Lifecycle.State.CREATED)
        if (foreground) refreshWindowInsets()
        if (!foreground) {
            keyboard.resetModifiers()
            scene.cancelPointerInput()
        }
    }

    @OptIn(InternalSkikoApi::class)
    @Suppress("DEPRECATION")
    fun setContent(content: @Composable () -> Unit) {
        check(!closed)
        scene.setContent {
            val theme = harmonySystemTheme.collectAsState().value.asComposeSystemTheme()
            CompositionLocalProvider(LocalSystemTheme provides theme, content = content)
        }
    }

    fun resize(width: Int, height: Int) {
        check(!closed)
        require(width >= 0 && height >= 0)
        val size = IntSize(width, height)
        scene.size = size
        info.containerSize = size
        info.containerDpSize = with(density) { size.toSize().toDpSize() }
        refreshWindowInsets()
        layer.resize(width, height)
    }

    fun setWindowViewport(windowId: Int, offsetInWindow: IntOffset) {
        if (closed) return
        this.windowId = windowId
        viewportOffset = offsetInWindow
        textInput.updateWindow(windowId, info.isWindowFocused)
        refreshWindowInsets()
    }

    private fun refreshWindowInsets() {
        insets.update(windowId, IntRect(viewportOffset, info.containerSize))
    }

    /** Dispatches a completed system back event and reports whether Compose consumed it. */
    fun dispatchSystemBack(): Boolean {
        if (closed || !info.isWindowFocused) return false
        if (textInput.dismissKeyboard()) return true
        val previous = backUnhandled
        backUnhandled = false
        try {
            backInput.backCompleted()
            return !backUnhandled
        }
        finally {
            backUnhandled = previous
        }
    }

    fun sendTouch(event: PointerEventType, pointers: List<ComposeScenePointer>, timeMillis: Long) {
        if (!closed) scene.sendPointerEvent(event, pointers, timeMillis = timeMillis)
    }

    /** Dispatches a drop at surface-local pixel coordinates. Files must be readable local paths. */
    fun dispatchDrop(position: Offset, data: DragAndDropTransferData): Boolean {
        if (closed || (!data.hasText && !data.hasFiles)) return false
        val size = info.containerSize
        if (!position.isFinite || position.x < 0 || position.y < 0 || position.x >= size.width || position.y >= size.height) return false
        scene.measureAndLayout()
        val event = DragAndDropEvent(data, position)
        val target = scene.rootDragAndDropNode
        if (!target.acceptDragAndDropTransfer(event)) return false
        try {
            target.onStarted(event)
            target.onEntered(event)
            target.onMoved(event)
            return target.onDrop(event)
        }
        finally {
            target.onEnded(event)
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    fun bindHardwareKeyboard(component: HarmonyXComponentHandle) {
        check(!closed)
        keyboard.attach(component)
    }

    fun cancelTouch() {
        if (!closed) scene.cancelPointerInput()
    }

    private fun invalidate() = layer.needRender()

    override fun close() {
        if (closed) return
        closed = true
        keyboard.close()
        textInput.close()
        layer.detach()
        layer.renderDelegate = null
        layer.onFramePresented = null
        try {
            scene.close()
        }
        finally {
            recomposer.close()
            try {
                owner.setLifecycleState(Lifecycle.State.DESTROYED)
            }
            finally {
                try { navigationOwner.navigationEventDispatcher.dispose() }
                finally {
                    try { owner.navigationEventDispatcher.dispose() }
                    finally { surface.close() }
                }
            }
        }
    }
}
