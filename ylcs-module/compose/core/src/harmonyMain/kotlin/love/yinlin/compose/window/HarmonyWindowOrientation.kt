package love.yinlin.compose.window

import androidx.compose.foundation.gestures.Orientation
import love.yinlin.foundation.PlatformContextProvider

interface HarmonyWindowOrientation {
    val current: Orientation

    fun set(orientation: Orientation?)
}

internal val harmonyWindowOrientations = mutableMapOf<PlatformContextProvider, HarmonyWindowOrientation>()
