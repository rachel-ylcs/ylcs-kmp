@file:OptIn(
    androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi::class,
    androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
)

package love.yinlin.harmony.verification

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.windowsizeclass.WindowSizeClass as MaterialWindowSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.flow.first
import platform.harmony.posix.getpid
import platform.harmony.ui.LOG_APP
import platform.harmony.ui.LOG_INFO
import platform.harmony.ui.OH_LOG_Print

@Composable
internal fun AdaptiveMaterialProbe(expanded: Boolean, showDetail: Boolean, onBack: () -> Unit, modifier: Modifier) {
    val window = LocalWindowInfo.current
    val density = LocalDensity.current
    if (window.containerSize.width <= 0 || window.containerSize.height <= 0) return
    val hostSize = with(density) { window.containerSize.toSize().toDpSize() }
    check(window.containerDpSize == hostSize) { "Expected Harmony window dp size to follow the XComponent density" }
    check(calculateWindowSizeClass() == MaterialWindowSizeClass.calculateFromSize(hostSize)) {
        "Expected Material window size class to use the XComponent size"
    }
    val hostClass = currentWindowAdaptiveInfoV2().windowSizeClass
    check(hostClass.isWidthAtLeastBreakpoint(600) == (hostSize.width >= 600.dp) &&
        hostClass.isHeightAtLeastBreakpoint(480) == (hostSize.height >= 480.dp)) {
        "Expected Adaptive breakpoints to use the XComponent size"
    }

    val logicalSize = DpSize((if (expanded) 900 else 400).dp, 900.dp)
    val fixture = remember(window, logicalSize, density) {
        object : WindowInfo by window {
            override val containerSize = with(density) { IntSize(logicalSize.width.roundToPx(), logicalSize.height.roundToPx()) }
            override val containerDpSize = logicalSize
        }
    }
    CompositionLocalProvider(LocalWindowInfo provides fixture) {
        VerifyAdaptiveLayout(expanded, showDetail, onBack, modifier)
    }
}

@Composable
private fun VerifyAdaptiveLayout(expanded: Boolean, showDetail: Boolean, onBack: () -> Unit, modifier: Modifier) {
    val info = currentWindowAdaptiveInfoV2()
    val type = NavigationSuiteScaffoldDefaults.navigationSuiteType(info)
    val expectedType = if (expanded) NavigationSuiteType.WideNavigationRailCollapsed else NavigationSuiteType.ShortNavigationBarCompact
    check(info.windowSizeClass.isWidthAtLeastBreakpoint(840) == expanded && type == expectedType) {
        "Unexpected Adaptive window classification for the ${if (expanded) "expanded" else "compact"} fixture: $info, $type"
    }
    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    val strategy = rememberListDetailSceneStrategy<String>(
        shouldHandleSinglePaneLayout = true,
        backNavigationBehavior = BackNavigationBehavior.PopLatest,
    )
    var scaffoldSize by remember(expanded) { mutableStateOf(IntSize.Zero) }
    var contentSize by remember(expanded) { mutableStateOf(IntSize.Zero) }
    var listBounds by remember(expanded) { mutableStateOf(Rect.Zero) }
    var detailBounds by remember(expanded) { mutableStateOf(Rect.Zero) }
    LaunchedEffect(expanded) {
        if (expanded) navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, "detail")
        val role = if (expanded) ListDetailPaneScaffoldRole.Detail else ListDetailPaneScaffoldRole.List
        check(navigator.currentDestination?.pane == role && navigator.scaffoldValue[role] == PaneAdaptedValue.Expanded) {
            "Adaptive navigator did not select the expected pane"
        }
        snapshotFlow {
            val suitePlaced = if (expanded) contentSize.width in 1 ..< scaffoldSize.width && contentSize.height == scaffoldSize.height
            else contentSize.width == scaffoldSize.width && contentSize.height in 1 ..< scaffoldSize.height
            val panesPlaced = listBounds.width > 0f && listBounds.height > 0f &&
                (!expanded || detailBounds.width > 0f && detailBounds.height > 0f && listBounds.right <= detailBounds.left)
            suitePlaced && panesPlaced
        }.first { it }
        val layout = if (expanded) "expanded rail=OK panes=2" else "compact bar=OK panes=1"
        OH_LOG_Print(LOG_APP, LOG_INFO, 0u, "RachelOhosProbe", "%{public}s", "PASS adaptive-material pid=${getpid()} layout=$layout")
    }
    NavigationSuiteScaffold(
        navigationItems = {
            NavigationSuiteItem(
                selected = true,
                onClick = {},
                icon = { Box(Modifier.size(12.dp).background(Color.DarkGray)) },
                label = { Text("列表") },
            )
        },
        modifier = modifier.onGloballyPositioned { scaffoldSize = it.size },
    ) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { contentSize = it.size }) {
            NavDisplay(
                backStack = if (showDetail) ["list", "detail"] else ["list"],
                onBack = onBack,
                sceneStrategies = [strategy],
                modifier = Modifier.fillMaxSize(),
                entryProvider = { key ->
                    if (key == "list") NavEntry(key, metadata = ListDetailSceneStrategy.listPane()) {
                        Box(Modifier.fillMaxSize().background(Color(0xFF425874)).onGloballyPositioned { listBounds = it.boundsInRoot() })
                    }
                    else NavEntry(key, metadata = ListDetailSceneStrategy.detailPane()) {
                        Box(Modifier.fillMaxSize().background(Color(0xFF427458)).onGloballyPositioned { detailBounds = it.boundsInRoot() })
                    }
                },
            )
        }
    }
}
