package love.yinlin.compose.window

import androidx.compose.foundation.gestures.Orientation
import love.yinlin.foundation.PlatformContextProvider

/** Window orientation access supplied by the owner of an ArkTS window. Use it on the UI thread. */
interface HarmonyWindowOrientation {
    val current: Orientation

    /** Passing null restores the host window's default orientation policy. */
    fun set(orientation: Orientation?)
}

internal val harmonyWindowOrientations = mutableMapOf<PlatformContextProvider, HarmonyWindowOrientation>()
