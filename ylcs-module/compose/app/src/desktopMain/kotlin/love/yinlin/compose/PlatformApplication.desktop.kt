package love.yinlin.compose

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.v2.Window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import love.yinlin.compose.state.rememberDerivedState
import love.yinlin.compose.ui.window.DragArea
import love.yinlin.concurrent.Launcher
import love.yinlin.lazy.BaseLazyReference
import love.yinlin.exception.catchingDefault
import love.yinlin.exception.cleaning
import love.yinlin.foundation.PlatformContext
import love.yinlin.platform.Fixup
import love.yinlin.platform.SwingWindowMaximizeBounds
import love.yinlin.platform.SwingWindowMinimize
import love.yinlin.uri.ImplicitUri
import love.yinlin.uri.RegularUri
import love.yinlin.uri.Uri
import org.jetbrains.compose.resources.DrawableResource
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI
import java.nio.file.Path
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalComposeUiApi::class)
@Stable
actual abstract class PlatformApplication<out A : PlatformApplication<A>> actual constructor(
    self: BaseLazyReference<A>,
    context: PlatformContext,
) : Application<A>(self, context) {
    constructor(self: BaseLazyReference<A>) : this(self, PlatformContext.Instance)

    @Composable
    protected open fun OverlayContent() {}

    // compose渲染相关配置

    /**
     * 离屏渲染
     */
    protected open val composeSwingRenderOnGraphics: Boolean = true

    /**
     * 原生View互作层
     */
    protected open val composeInteropBlending: Boolean = true

    // 这些配置都是非状态变量作为初始值表达, 需要监听变化请使用 controller

    /**
     * 命令行参数
     */
    protected open val commandArgs: Array<String> = []

    /**
     * 标题
     */
    protected open val title: String = ""

    /**
     * 图标
     */
    protected open val icon: DrawableResource? = null

    /**
     * 初始尺寸
     */
    protected open val initSize: DpSize = DpSize(1200.dp, 700.dp)

    /**
     * 最小尺寸
     */
    protected open val minSize: DpSize = DpSize(360.dp, 640.dp)

    /**
     * 圆角窗口
     */
    protected open val roundedCorner: Boolean = true

    /**
     * 标题栏
     */
    @Composable
    protected open fun TopBar(controller: WindowController, onExit: () -> Unit) = DefaultTopBar(controller, onExit)

    private val windows = ApplicationWindowManager(this)

    fun openWindow(window: ApplicationWindow) = windows.open(window)

    val controller by lazy {
        WindowController(
            placement = WindowPlacement.Floating,
            isMinimized = false,
            position = WindowPosition.Aligned(Alignment.Center),
            initSize = initSize,
            initTitle = title,
            initIcon = icon,
            initRoundedCorner = roundedCorner
        )
    }

    private val windowLauncher = Launcher()

    val mainScope = MainScope()

    fun run() {
        // 配置 compose 渲染
        if (composeSwingRenderOnGraphics) System.setProperty("compose.swing.render.on.graphics", "true")
        if (composeInteropBlending) System.setProperty("compose.interop.blending", "true")
        val isAOTMode = System.getProperty("compose.aot.training-run") == "true"

        @OptIn(InternalComposeUiApi::class)
        registerSkikoComposeImplementation()

        var closeRequested = false

        cleaning({
            initApplication(scope = mainScope)

            application(exitProcessOnExit = false) {
                val onMainWindowClose = {
                    if (!closeRequested) {
                        closeRequested = true
                        cleaning(::destroyPoolBefore) {
                            cleaning(windows::close, ::exitApplication)
                        }
                    }
                }

                if (isAOTMode) {
                    LaunchedEffect(Unit) {
                        controller.title = "AOT Running"
                        delay(10.seconds)
                        onMainWindowClose()
                    }
                }

                // 主窗口
                Window(
                    onCloseRequest = onMainWindowClose,
                    title = controller.title,
                    icon = controller.iconPainter,
                    visible = controller.visible,
                    decoration = WindowDecoration.Undecorated(),
                    resizable = !controller.maximize,
                    transparent = true,
                    alwaysOnTop = controller.alwaysOnTop,
                    state = controller.rawState,
                ) {
                    val handle = remember(window) { lazy(LazyThreadSafetyMode.NONE) { window.windowHandle } }
                    DisposableEffect(window) {
                        onDispose {
                            if (handle.isInitialized() && this@PlatformApplication.windowHandle == handle.value) this@PlatformApplication.windowHandle = null
                        }
                    }

                    LaunchedEffect(window) {
                        Fixup.SwingWindowMaximizeBounds(window)
                        this@PlatformApplication.windowHandle = handle.value

                        windowLauncher { initPoolLater(this) }
                    }

                    Fixup.SwingWindowMinimize(this, minSize)

                    val useRoundedCorner by rememberDerivedState { !controller.maximize && controller.roundedCorner }
                    val borderWidth = Theme.border.v10 / 2
                    val borderColor = Theme.color.outline.copy(alpha = 0.5f)
                    val borderShape = if (useRoundedCorner) Theme.shape.v1 else Theme.shape.rectangle

                    ComposedLayout(modifier = Modifier.fillMaxSize().clip(borderShape).border(borderWidth, borderColor, borderShape)) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            DragArea(
                                enabled = !controller.maximize,
                                onDoubleClick = { controller.toggleMaximize() },
                            ) {
                                TopBar(controller, onMainWindowClose)
                            }

                            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                Content()
                                OverlayContent()
                            }
                        }
                    }
                }

                // 托盘
                val tray = controller.tray
                if (tray.visible) {
                    Tray(
                        icon = tray.painter ?: controller.iconPainter,
                        state = tray.state,
                        tooltip = controller.title,
                        onAction = { tray.onDoubleClick?.invoke() }
                    )
                }

                // 多窗口
                windows.Content()
            }
        }) {
            cleaning({
                windows.close()
                if (!closeRequested) destroyPoolBefore()
            }) {
                cleaning(::destroyPool) {
                    mainScope.cancel()
                    exitProcess(0)
                }
            }
        }
    }

    actual fun backHome() { controller.minimize = true }

    @Suppress("BlockingMethodInNonBlockingContext")
    actual suspend fun openUri(uri: String): Boolean = catchingDefault(false) {
        val desktop = Desktop.getDesktop()
        val target = URI.create(uri)
        if (target.scheme.equals("file", ignoreCase = true)) {
            if (desktop.isSupported(Desktop.Action.OPEN)) {
                desktop.open(Path.of(target).toFile())
                true
            }
            else false
        }
        else if (desktop.isSupported(Desktop.Action.BROWSE)) {
            desktop.browse(target)
            true
        }
        else false
    }

    actual suspend fun copyText(text: String): Boolean {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        val selection = StringSelection(text)
        clipboard.setContents(selection, null)
        return true
    }

    actual fun implicitFileUri(uri: Uri): ImplicitUri = RegularUri(uri.toString())
}
