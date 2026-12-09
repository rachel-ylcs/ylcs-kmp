package love.yinlin.compose

import kotlinx.coroutines.DisposableHandle
import love.yinlin.compose.extension.staticLocalComposition

val LocalHarmonyMemoryPressure = staticLocalComposition<((() -> Unit) -> DisposableHandle)?> { null }
val LocalHarmonySurfaceId = staticLocalComposition<String?> { null }
