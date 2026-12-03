package org.jetbrains.compose.resources

import androidx.compose.ui.text.intl.Locale
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import org.jetbrains.skiko.SystemTheme
import org.jetbrains.skiko.currentSystemTheme
import platform.harmony.ui.DISPLAY_MANAGER_OK
import platform.harmony.ui.OH_NativeDisplayManager_GetDefaultDisplayVirtualPixelRatio

@Suppress("DEPRECATION")
internal actual fun getSystemEnvironment(): ResourceEnvironment {
    val locale = Locale.current
    val density = memScoped {
        val scale = alloc<FloatVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayVirtualPixelRatio(scale.ptr) == DISPLAY_MANAGER_OK &&
            scale.value.isFinite() && scale.value > 0f) scale.value else 1f
    }
    return ResourceEnvironment(
        language = LanguageQualifier(locale.language),
        script = ScriptQualifier(locale.script),
        region = RegionQualifier(locale.region),
        theme = ThemeQualifier.selectByValue(currentSystemTheme == SystemTheme.DARK),
        density = DensityQualifier.selectByDensity(density),
    )
}
