package org.jetbrains.compose.resources

import androidx.compose.ui.text.intl.Locale
import love.yinlin.platform.harmony.core.HarmonyDisplayManager
import org.jetbrains.skiko.SystemTheme
import org.jetbrains.skiko.currentSystemTheme

@Suppress("DEPRECATION")
internal actual fun getSystemEnvironment(): ResourceEnvironment {
    val locale = Locale.current
    val density = HarmonyDisplayManager.GetDefaultDisplayVirtualPixelRatio()
    return ResourceEnvironment(
        language = LanguageQualifier(locale.language),
        script = ScriptQualifier(locale.script),
        region = RegionQualifier(locale.region),
        theme = ThemeQualifier.selectByValue(currentSystemTheme == SystemTheme.DARK),
        density = DensityQualifier.selectByDensity(density),
    )
}
