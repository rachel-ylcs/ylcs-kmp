package love.yinlin.compose

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.DisposableHandle

/** The active surface's subscription hook for host memory pressure events. */
val LocalHarmonyMemoryPressure = staticCompositionLocalOf<((() -> Unit) -> DisposableHandle)?> { null }
