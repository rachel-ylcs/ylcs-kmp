package love.yinlin.compose.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import love.yinlin.compose.LocalHarmonySurfaceId
import love.yinlin.compose.LocalPlatformContext
import love.yinlin.compose.extension.rememberNull
import love.yinlin.compose.extension.rememberState

@Stable
abstract class PlatformViewState<V : HarmonyPlatformView, P : Any> : BasicPlatformViewState<V, P>() {
    protected abstract fun factory(environment: PlatformViewEnvironment): V

    @Composable
    final override fun Render(parameters: P, modifier: Modifier) {
        val surfaceId = checkNotNull(LocalHarmonySurfaceId.current) { "A Harmony platform view requires a Compose XComponent" }
        val context = LocalPlatformContext.current
        val focus = LocalFocusManager.current
        val density = LocalDensity.current.density

        key(this, surfaceId, context, focus) {
            val slot = remember { PlatformViewSlot(this) }
            var view: V? by rememberNull()
            var bounds by rememberState { Rect.Zero }
            var visible by rememberState { Rect.Zero }

            DisposableEffect(slot) {
                val mounted = slot.create(parameters) {
                    factory(PlatformViewEnvironment(surfaceId, context) { focus.clearFocus(force = true) })
                }
                slot.onForgotten = mounted::hide
                view = mounted
                onDispose {
                    platformViewCleanup(mounted::hide, slot::finish)
                }
            }

            LaunchedEffect(slot, parameters) {
                slot.update(parameters)
            }

            LaunchedEffect(view, bounds, visible, density) {
                val mounted = view ?: return@LaunchedEffect
                if (bounds.isEmpty || visible.isEmpty) mounted.hide()
                else mounted.place(
                    bounds = Rect(bounds.left / density, bounds.top / density, bounds.right / density, bounds.bottom / density),
                    visibleBounds = Rect(visible.left / density, visible.top / density, visible.right / density, visible.bottom / density)
                )
            }

            Box(modifier = modifier.onGloballyPositioned { coordinates ->
                val root = coordinates.findRootCoordinates()
                bounds = root.localBoundingBoxOf(coordinates, clipBounds = false)
                visible = root.localBoundingBoxOf(coordinates).intersect(Rect(0f, 0f, root.size.width.toFloat(), root.size.height.toFloat()))
            })
        }
    }
}
