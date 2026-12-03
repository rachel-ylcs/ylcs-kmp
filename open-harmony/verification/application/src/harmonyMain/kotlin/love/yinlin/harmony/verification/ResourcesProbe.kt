@file:OptIn(
    org.jetbrains.compose.resources.ExperimentalResourceApi::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
)

package love.yinlin.harmony.verification

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.runBlocking
import love.yinlin.harmony.verification.resources.Res
import love.yinlin.harmony.verification.resources.Workbench_Regular
import love.yinlin.harmony.verification.resources.resource_raster
import love.yinlin.harmony.verification.resources.resource_vector
import love.yinlin.harmony.verification.resources.resources_caption
import love.yinlin.harmony.verification.resources.resources_theme
import love.yinlin.harmony.verification.resources.resources_title
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.MissingResourceException
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.jetbrains.skiko.SystemTheme
import org.jetbrains.skiko.currentSystemTheme
import platform.harmony.posix.getpid
import platform.harmony.ui.LOG_APP
import platform.harmony.ui.LOG_INFO
import platform.harmony.ui.OH_LOG_Print

internal fun verifyHarmonyResources() = runBlocking {
    val text = Res.readBytes("files/bytes.txt").decodeToString().trimEnd()
    check(text == "OHOS resource UTF-8 · 资源") { "Unexpected HAP rawfile contents: $text" }
    val uri = Res.getUri("files/bytes.txt")
    check(uri == "resource://rawfile/composeResources/love.yinlin.harmony.verification.resources/files/bytes.txt") {
        "Unexpected HAP resource URI: $uri"
    }
    check(runCatching { Res.readBytes("files/missing.txt") }.exceptionOrNull() is MissingResourceException)
    check(runCatching { Res.getUri("files/../bytes.txt") }.exceptionOrNull() is IllegalArgumentException)
    check(getString(Res.string.resources_caption) == "Loaded from HAP") { "Unable to load the string table from the HAP" }
    val expected = if (Locale.current.language == "zh") "Compose 资源" else "Compose Resources"
    check(getString(Res.string.resources_title) == expected) { "Incorrect localized title from the HAP" }
    check(getString(Res.string.resources_theme) == expectedThemeLabel(currentSystemTheme == SystemTheme.DARK)) {
        "Incorrect theme-qualified string from the HAP"
    }
}

@Composable
internal fun ResourcesProbe(modifier: Modifier, onThemeLaidOut: (Boolean) -> Unit) {
    val bitmap = imageResource(Res.drawable.resource_raster)
    remember(bitmap) {
        check(bitmap.toPixelMap()[0, 0] == Color(0xFFE6AB53)) { "Unexpected HAP bitmap color" }
    }
    val vector = vectorResource(Res.drawable.resource_vector)
    check(vector.defaultWidth == 48.dp && vector.defaultHeight == 48.dp) { "Unexpected vector dimensions from the HAP" }
    val label = stringResource(Res.string.resources_title)
    val caption = stringResource(Res.string.resources_caption)
    val dark = isSystemInDarkTheme()
    val themeLabel = stringResource(Res.string.resources_theme)
    val family = FontFamily(Font(Res.font.Workbench_Regular))
    val report = remember { ResourcesProbeReport() }
    val colors = MaterialTheme.colorScheme
    Surface(modifier, color = colors.surfaceVariant, contentColor = colors.onSurfaceVariant, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicText(label, style = MaterialTheme.typography.titleSmall.copy(color = colors.onSurfaceVariant),
                onTextLayout = {
                    check(it.size.width > 0 && it.lineCount == 1) { "Expected the packaged title to be laid out" }
                })
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(bitmap, contentDescription = null, modifier = Modifier.size(34.dp))
                Image(painterResource(Res.drawable.resource_vector), contentDescription = null, modifier = Modifier.size(38.dp))
            }
            BasicText(caption, style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant, fontFamily = family, fontSize = 14.sp),
                onTextLayout = {
                    check(it.size.width > 0 && it.lineCount == 1) { "Expected text rendered with the packaged font" }
                    if (!report.logged) {
                        report.logged = true
                        OH_LOG_Print(LOG_APP, LOG_INFO, 0u, "RachelOhosProbe", "%{public}s",
                            "PASS compose-resources pid=${getpid()} strings=OK raster=OK vector=OK font=OK")
                    }
                })
            BasicText(themeLabel, style = MaterialTheme.typography.labelMedium.copy(color = colors.onSurfaceVariant),
                onTextLayout = {
                    if (it.size.width > 0 && themeLabel == expectedThemeLabel(dark)) onThemeLaidOut(dark)
                })
        }
    }
}

private fun expectedThemeLabel(dark: Boolean): String = if (dark) "深色系统主题" else "浅色系统主题"

private class ResourcesProbeReport {
    var logged = false
}
