@file:OptIn(
    androidx.compose.ui.InternalComposeUiApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
    kotlin.experimental.ExperimentalNativeApi::class,
)

package love.yinlin.harmony.verification

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.MaterialTheme as Material2Theme
import androidx.compose.material.Surface as Material2Surface
import androidx.compose.material.lightColors
import androidx.compose.material3.Button
import androidx.compose.material3.CalendarLocale
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.HarmonyComposeScene
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.scene.ComposeScenePointer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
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
import kotlin.native.setUnhandledExceptionHook
import kotlin.native.terminateWithUnhandledException

private const val INITIAL = 0xFF10243C.toInt()
private const val UPDATED = 0xFF137B70.toInt()
private const val FIRST_MARKER = 0xFFEAA53C.toInt()
private const val SECOND_MARKER = 0xFF577DE1.toInt()
private const val MARKER_INSET = 8
private const val MARKER_SIZE = 16
private const val ANIMATION_MARKER = 0xFFEB6A93.toInt()
private const val ANIMATION_X = 48
private const val LIST_Y = 32
private const val VECTOR_X = 72
private const val MATERIAL2_MARKER = 0xFFAD7649.toInt()
private const val MATERIAL3_MARKER = 0xFF875DB0.toInt()
private const val FIRST_ITEM = 0xFFA978DC.toInt()
private const val LAST_ITEM = 0xFF9ACB50.toInt()
private const val LOG_TAG = "RachelOhosProbe"

private val surfaces = mutableMapOf<CPointer<OH_NativeXComponent>, HarmonyComposeScene>()
private var isForeground = false
private var windowId = 0
private var viewportOffset = IntOffset.Zero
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
        setUnhandledExceptionHook { failure ->
            logComposeFailure(failure)
            terminateWithUnhandledException(failure)
        }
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

@CName("rachel_ohos_set_compose_viewport")
fun setComposeViewport(id: Int, left: Int, top: Int): Boolean = guarded {
    windowId = id
    viewportOffset = IntOffset(left, top)
    surfaces.values.forEach { it.setWindowViewport(windowId, viewportOffset) }
}

@CName("rachel_ohos_dispatch_compose_back")
fun dispatchComposeBack(): Boolean {
    var consumed = false
    return guarded { consumed = surfaces.values.singleOrNull()?.dispatchSystemBack() == true } && consumed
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
        val scene = try {
            HarmonyComposeScene(surface, { canvas -> guarded { witness.drawn(canvas) } }, witness::presented, isForeground)
        }
        catch (failure: Throwable) {
            surface.close()
            throw failure
        }
        try {
            verifyMaterialCalendar()
            scene.setWindowViewport(windowId, viewportOffset)
            scene.setContent { ComposeProbePage(witness::insetsLaidOut, witness::themeLaidOut, witness::clipboardLaidOut) }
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
    logComposeFailure(failure)
    false
}

private fun logComposeFailure(failure: Throwable) {
    OH_LOG_Print(LOG_APP, LOG_ERROR, 0u, LOG_TAG, "%{public}s", "FAIL pid=${getpid()} Compose UI ${failure.stackTraceToString()}")
}

@Composable
private fun ComposeProbePage(onInsetsLaidOut: (Int, Int, Boolean) -> Unit, onThemeLaidOut: (Boolean) -> Unit, onClipboardLaidOut: (ClipboardProbeOutcome) -> Unit) {
    var taps by remember { mutableIntStateOf(0) }
    var showDetail by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val progress = remember { Animatable(0f) }
    val density = LocalDensity.current
    val markerSize = with(density) { MARKER_SIZE.toDp() }
    LaunchedEffect(taps) {
        if (taps == 1) {
            listState.scrollToItem(2)
            progress.animateTo(1f, tween(durationMillis = 7000, easing = LinearEasing))
        }
    }
    Box(
        modifier = Modifier.fillMaxSize().drawBehind {
            val color = when (val fraction = progress.value) {
                0f -> Color(INITIAL)
                1f -> Color(UPDATED)
                else -> lerp(Color(INITIAL), Color(UPDATED), fraction)
            }
            drawRect(color)
        }
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.windowInsetsPadding(WindowInsets(left = MARKER_INSET, top = MARKER_INSET))) {
                Spacer(Modifier.size(markerSize).background(Color(FIRST_MARKER)))
                Spacer(Modifier.size(markerSize).background(Color(SECOND_MARKER)))
            }
            val inset = with(density) { MARKER_INSET.toDp() }
            LazyColumn(
                modifier = Modifier.offset(x = inset, y = with(density) { LIST_Y.toDp() }).size(markerSize),
                state = listState,
            ) {
                items(3) { index ->
                    val color = when (index) {
                        0 -> FIRST_ITEM
                        2 -> LAST_ITEM
                        else -> FIRST_MARKER
                    }
                    Spacer(Modifier.fillMaxWidth().height(markerSize).background(Color(color)))
                }
            }
            AnimatedVisibility(
                visible = taps > 0,
                modifier = Modifier.offset(x = with(density) { ANIMATION_X.toDp() }, y = inset),
                enter = fadeIn(tween(220)),
            ) {
                Spacer(Modifier.size(markerSize).background(Color(ANIMATION_MARKER)))
            }
            val vectorInset = with(density) { VECTOR_X.toDp() }
            val materialY = with(density) { LIST_Y.toDp() }
            val vector = remember { probeAnimatedVector() }
            Image(rememberAnimatedVectorPainter(vector, atEnd = taps > 0), contentDescription = null,
                modifier = Modifier.offset(x = vectorInset, y = inset).size(markerSize * 2, markerSize))
            Material2Theme(colors = lightColors(surface = Color(MATERIAL2_MARKER))) {
                Material2Surface(Modifier.offset(x = vectorInset, y = materialY).size(markerSize)) {}
            }
            val markerColor = Color(MATERIAL3_MARKER)
            val colors = if (isSystemInDarkTheme()) darkColorScheme(surface = markerColor) else lightColorScheme(surface = markerColor)
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.offset(x = vectorInset + markerSize, y = materialY).size(markerSize)) {}
                AdaptiveMaterialProbe(expanded = taps > 0, showDetail = showDetail, onBack = { showDetail = false },
                    modifier = Modifier.align(Alignment.CenterEnd).size(220.dp, 208.dp))
                ResourcesProbe(Modifier.align(Alignment.CenterStart).padding(start = 12.dp), onThemeLaidOut)
                ClipboardProbe(taps > 0, Modifier.align(Alignment.BottomStart), onClipboardLaidOut)
                WindowInsetsProbe(returnedToList = taps > 0 && !showDetail, modifier = Modifier.align(Alignment.BottomCenter),
                    onLaidOut = onInsetsLaidOut)
                ImeProbe(Modifier.align(Alignment.TopCenter), Modifier.align(Alignment.BottomCenter))
                Button(onClick = {
                    taps++
                    showDetail = true
                }, modifier = Modifier.align(Alignment.Center)) {
                    BasicText("Material 3 · 鸿蒙\n触摸次数  $taps",
                        style = TextStyle(color = MaterialTheme.colorScheme.onPrimary, fontSize = 24.sp),
                        onTextLayout = { check(it.lineCount == 2 && it.size.width > 0) { "Expected two lines of Foundation text" } })
                }
            }
        }
    }
}

private fun verifyMaterialCalendar() {
    val formatter = DatePickerDefaults.dateFormatter()
    check(formatter.formatMonthYear(0L, CalendarLocale("en-US")) == "January 1970") {
        "Expected Material 3 to format the UTC epoch with English calendar data"
    }
    val arabic = formatter.formatDate(0L, CalendarLocale("ar-EG")).orEmpty()
    check("١٩٧٠" in arabic) { "Expected Material 3 to use the locale's date digits, got $arabic" }
    OH_LOG_Print(LOG_APP, LOG_INFO, 0u, LOG_TAG, "%{public}s", "PASS material-date pid=${getpid()} locales=en-US,ar-EG")
}

private class FrameWitness(private val surface: HarmonySkiaSurface) {
    private var pendingInsets: String? = null
    private var laidOutTheme: Boolean? = null
    private var presentedTheme: Boolean? = null
    private var clipboardOutcome: ClipboardProbeOutcome? = null
    private var clipboardPresented = false
    private var phase = 0
    private var drawnPhase: String? = null
    private var sawIntermediateFrame = false
    private var sawVectorMotion = false

    fun drawn(canvas: Canvas) {
        if (phase >= 2) return
        Bitmap().use { pixel ->
            check(pixel.allocN32Pixels(VECTOR_X + 2 * MARKER_SIZE, LIST_Y + MARKER_SIZE))
            check(canvas.readPixels(pixel, 0, 0)) { "Could not read the Compose frame markers" }
            val color = pixel.getColor(0, 0)
            if (phase == 1 && color != INITIAL && color != UPDATED) sawIntermediateFrame = true
            val vectorY = MARKER_INSET + 5
            if (phase == 1 && (12 .. 20).any { pixel.getColor(VECTOR_X + it, vectorY) == VECTOR_MARKER }) sawVectorMotion = true
            val readyPhase = when {
                phase == 0 && color == INITIAL -> "initial"
                phase == 1 && color == UPDATED -> "updated"
                else -> null
            }
            if (readyPhase != null) {
                val x = MARKER_INSET
                val y = MARKER_INSET
                check(pixel.getColor(x - 1, y) == color && pixel.getColor(x, y - 1) == color &&
                    pixel.getColor(x, y) == FIRST_MARKER && pixel.getColor(x + MARKER_SIZE - 1, y) == FIRST_MARKER &&
                    pixel.getColor(x + MARKER_SIZE, y) == SECOND_MARKER && pixel.getColor(x + 2 * MARKER_SIZE, y) == color) {
                    "Expected Foundation Layout to place two adjacent markers inside the window insets"
                }
                val updated = readyPhase == "updated"
                check(pixel.getColor(x, LIST_Y) == if (updated) LAST_ITEM else FIRST_ITEM) {
                    "Expected Foundation LazyColumn to draw the visible item"
                }
                check(pixel.getColor(ANIMATION_X, y) == if (updated) ANIMATION_MARKER else color) {
                    "Expected Animation to show the marker after the tap"
                }
                val vectorStart = VECTOR_X + 5
                val vectorEnd = vectorStart + VECTOR_DISTANCE
                check(pixel.getColor(vectorStart, vectorY) == if (updated) color else VECTOR_MARKER) {
                    "Expected the animated vector at its starting position"
                }
                check(pixel.getColor(vectorEnd, vectorY) == if (updated) VECTOR_MARKER else color) {
                    "Expected the animated vector at its ending position"
                }
                check(pixel.getColor(VECTOR_X + 5, LIST_Y + 5) == MATERIAL2_MARKER &&
                    pixel.getColor(VECTOR_X + MARKER_SIZE + 5, LIST_Y + 5) == MATERIAL3_MARKER) {
                    "Expected Material and Material 3 surfaces to draw their themed colors"
                }
                if (updated) {
                    check(sawIntermediateFrame) { "Animation Core did not draw an intermediate frame" }
                    check(sawVectorMotion) { "Animation Graphics did not draw the vector along the motion path" }
                }
            }
            drawnPhase = readyPhase
        }
    }

    fun insetsLaidOut(navigation: Int, ime: Int, returnedToList: Boolean) {
        val route = if (returnedToList) "list" else "ready"
        pendingInsets = "PASS harmony-insets pid=${getpid()} navigation=$navigation layout=OK ime=$ime route=$route"
    }

    fun themeLaidOut(dark: Boolean) { laidOutTheme = dark }

    fun clipboardLaidOut(outcome: ClipboardProbeOutcome) { clipboardOutcome = outcome }

    fun presented() {
        pendingInsets?.let {
            OH_LOG_Print(LOG_APP, LOG_INFO, 0u, LOG_TAG, "%{public}s", it)
            pendingInsets = null
        }
        val theme = laidOutTheme
        if (theme != null && theme != presentedTheme) {
            presentedTheme = theme
            val mode = if (theme) "dark" else "light"
            OH_LOG_Print(LOG_APP, LOG_INFO, 0u, LOG_TAG, "%{public}s", "PASS harmony-theme pid=${getpid()} mode=$mode resources=OK")
        }
        val clipboard = clipboardOutcome
        if (clipboard != null && !clipboardPresented) {
            clipboardPresented = true
            OH_LOG_Print(LOG_APP, LOG_INFO, 0u, LOG_TAG, "%{public}s", "RESULT harmony-clipboard pid=${getpid()} outcome=${clipboard.logValue}")
        }
        val message = drawnPhase ?: return
        drawnPhase = null
        phase++
        val backend = surface.renderApi.name
        val details = surface.vulkanFallbackReason?.let { " vulkanFallback=$it" }.orEmpty()
        val animation = if (message == "updated") " animation=OK" else ""
        OH_LOG_Print(LOG_APP, LOG_INFO, 0u, LOG_TAG, "%{public}s",
            "PASS compose-ui pid=${getpid()} frame=$message surface=XComponent backend=$backend layout=OK foundation=OK$animation vector=OK material=OK$details")
    }
}
