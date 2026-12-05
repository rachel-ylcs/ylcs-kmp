package androidx.compose.material3

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocaleList
import androidx.compose.ui.text.intl.Locale

public actual typealias CalendarLocale = Locale

@Composable
@ReadOnlyComposable
internal actual fun defaultLocale(): CalendarLocale =
    LocalLocaleList.current.firstOrNull() ?: Locale.current

internal fun calendarLocaleLanguageTag(locale: CalendarLocale): String = locale.toLanguageTag()
