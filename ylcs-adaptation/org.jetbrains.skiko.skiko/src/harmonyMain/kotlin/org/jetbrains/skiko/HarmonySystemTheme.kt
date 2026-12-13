package org.jetbrains.skiko

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import love.yinlin.platform.harmony.core.HarmonyResourceManager
import love.yinlin.platform.harmony.core.HarmonyResourceManager.ColorMode

private val systemTheme = MutableStateFlow(SystemTheme.UNKNOWN)

actual val currentSystemTheme: SystemTheme get() = systemTheme.value

@InternalSkikoApi
val harmonySystemTheme: StateFlow<SystemTheme> = systemTheme.asStateFlow()

/** Reads the Ability's effective color mode from an open resource manager. */
@InternalSkikoApi
fun refreshHarmonySystemTheme(manager: HarmonyResourceManager): Boolean {
    val configuration = manager.getResourceConfiguration() ?: return false
    val mode = try { configuration.colorMode }
    finally { manager.releaseConfiguration(configuration) }
    systemTheme.value = when (mode) {
        ColorMode.Dark -> SystemTheme.DARK
        ColorMode.Light -> SystemTheme.LIGHT
        ColorMode.Unknown -> SystemTheme.UNKNOWN
    }
    return true
}
