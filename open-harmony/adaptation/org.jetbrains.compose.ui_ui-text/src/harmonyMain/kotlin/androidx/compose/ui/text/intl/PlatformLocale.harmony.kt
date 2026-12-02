@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package androidx.compose.ui.text.intl

import kotlinx.cinterop.toKString
import platform.harmony.posix.getenv

internal actual fun createPlatformLocaleDelegate(): PlatformLocaleDelegate = object : PlatformLocaleDelegate {
    @Deprecated("Locale changes are not observed by Compose snapshot state")
    override val current: LocaleList get() {
        val name = sequenceOf("LC_ALL", "LC_MESSAGES", "LANG")
            .mapNotNull { getenv(it)?.toKString()?.takeIf(String::isNotBlank) }
            .firstOrNull() ?: "und"
        return LocaleList(Locale(name))
    }
}
