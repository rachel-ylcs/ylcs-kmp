package org.jetbrains.compose.resources

import androidx.compose.ui.text.intl.Locale
import org.jetbrains.skiko.SystemTheme
import org.jetbrains.skiko.window.NativeDesktop

@Suppress("DEPRECATION")
internal actual fun getSystemLocales(): List<ResourceLocale> =
    NativeDesktop.preferredLocales().map { ResourceLocale(Locale(it)) }.ifEmpty { [ResourceLocale(Locale.current)] }

internal actual fun getSystemEnvironment(): ResourceEnvironment {
    return ResourceEnvironment(
        locales = getSystemLocales(),
        theme = ThemeQualifier.selectByValue(NativeDesktop.systemTheme() == SystemTheme.DARK),
        density = DensityQualifier.selectByDensity(resourceDisplayScale()),
    )
}
