package org.jetbrains.compose.resources

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.intl.Locale
import org.jetbrains.skiko.SystemTheme
import org.jetbrains.skiko.window.NativeDesktop

@Suppress("DEPRECATION")
private fun systemResourceLocales(): List<ResourceLocale> =
    NativeDesktop.preferredLocales().map { ResourceLocale(Locale(it)) }.ifEmpty { [ResourceLocale(Locale.current)] }

@Composable
internal actual fun getSystemLocales(): List<ResourceLocale> = systemResourceLocales()

internal actual fun getSystemEnvironment(): ResourceEnvironment {
    return ResourceEnvironment(
        locales = systemResourceLocales(),
        theme = ThemeQualifier.selectByValue(NativeDesktop.systemTheme() == SystemTheme.DARK),
        density = DensityQualifier.selectByDensity(resourceDisplayScale()),
    )
}
