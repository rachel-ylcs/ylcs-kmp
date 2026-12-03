package love.yinlin.harmony.verification

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

@Composable
internal fun WindowInsetsProbe(returnedToList: Boolean, modifier: Modifier, onLaidOut: (Int, Int, Boolean) -> Unit) {
    val density = LocalDensity.current
    val navigation = WindowInsets.navigationBars.getBottom(density)
    val system = WindowInsets.systemBars.getBottom(density)
    val ime = WindowInsets.ime.getBottom(density)
    val height = LocalWindowInfo.current.containerSize.height
    val report = remember(navigation, returnedToList) { WindowInsetsProbeReport() }
    val label = if (returnedToList) "系统返回 · 已回到列表" else "底部系统边距"
    Box(modifier.navigationBarsPadding()) {
        Surface(Modifier.padding(bottom = 6.dp), color = Color(0xFFF6F2FF), shape = MaterialTheme.shapes.small) {
            BasicText(
                "$label  ·  ${navigation}px",
                Modifier.onGloballyPositioned {
                    val bottom = it.boundsInRoot().bottom
                    if (!report.logged && navigation > 0 && height - bottom + 1f >= navigation) {
                        report.logged = true
                        check(system >= navigation && ime == 0) { "Unexpected system or idle keyboard insets" }
                        onLaidOut(navigation, ime, returnedToList)
                    }
                }.padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFF2B1D42)),
            )
        }
    }
}

private class WindowInsetsProbeReport {
    var logged = false
}
