package org.jetbrains.compose.resources

import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import love.yinlin.platform.harmony.core.HarmonyDisplayManager
import org.jetbrains.skiko.SystemTheme
import org.jetbrains.skiko.currentSystemTheme

@Suppress("DEPRECATION")
internal actual fun getSystemLocales(): List<ResourceLocale> =
    LocaleList.current.map(::ResourceLocale).ifEmpty { [ResourceLocale(Locale.current)] }

internal actual fun getSystemEnvironment(): ResourceEnvironment {
    val density = HarmonyDisplayManager.getDefaultDisplayVirtualPixelRatio()
    return ResourceEnvironment(
        locales = getSystemLocales(),
        theme = ThemeQualifier.selectByValue(currentSystemTheme == SystemTheme.DARK),
        density = DensityQualifier.selectByDensity(density),
    )
}
