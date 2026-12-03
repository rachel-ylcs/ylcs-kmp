package love.yinlin.harmony.verification

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.posix.getpid
import platform.harmony.ui.LOG_APP
import platform.harmony.ui.LOG_INFO
import platform.harmony.ui.OH_LOG_Print

@Composable
internal fun ImeProbe(editorModifier: Modifier, insetModifier: Modifier) {
    val state = rememberTextFieldState()
    val ime = WindowInsets.ime.getBottom(LocalDensity.current)
    val height = LocalWindowInfo.current.containerSize.height
    val text = state.text.toString()
    val composition = state.composition
    val selection = state.selection
    var modernFocused by remember { mutableStateOf(false) }
    var legacyFocused by remember { mutableStateOf(false) }
    var legacy by remember { mutableStateOf(TextFieldValue("legacy")) }
    val reportedText = when (text) {
        "", "hio", "hi" -> text
        else -> "other"
    }
    var wasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(ime, text) {
        if (ime > 0) wasVisible = true
        if (wasVisible) logIme("ime=$ime text=$reportedText")
    }
    LaunchedEffect(text, composition) {
        when (text) {
            "ni🙂", "ni好", "你好", "hello world" -> {
                val range = composition?.let { "${it.start},${it.end}" } ?: "committed"
                logIme("preview=$range text=$text")
            }
        }
    }
    LaunchedEffect(modernFocused, selection, reportedText) {
        if (modernFocused) logIme("modern=${selection.start},${selection.end} text=$reportedText")
    }
    LaunchedEffect(legacyFocused, legacy) {
        if (legacyFocused) {
            val content = when (legacy.text) {
                "legacy", "h" -> legacy.text
                else -> "other"
            }
            logIme("legacy=${legacy.selection.start},${legacy.selection.end} text=$content")
        }
    }
    LaunchedEffect(legacyFocused, ime) {
        if (legacyFocused) logIme("legacyIme=$ime")
    }
    val style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)
    Column(editorModifier.padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(Modifier.width(190.dp), shape = MaterialTheme.shapes.small) {
                BasicTextField(
                    state = state,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = style,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.onFocusChanged { modernFocused = it.isFocused }.onGloballyPositioned {
                        val bounds = it.boundsInRoot()
                        if (bounds.width > 0 && bounds.height > 0) {
                            logIme("editor=${bounds.left.roundToInt()},${bounds.top.roundToInt()},${bounds.right.roundToInt()},${bounds.bottom.roundToInt()}")
                        }
                    },
                    decorator = { inner ->
                        Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            if (text.isEmpty()) BasicText("系统输入法测试", style = MaterialTheme.typography.bodyMedium)
                            inner()
                        }
                    },
                )
            }
            Surface(Modifier.width(110.dp), shape = MaterialTheme.shapes.small) {
                BasicTextField(
                    value = legacy,
                    onValueChange = { legacy = it },
                    singleLine = true,
                    textStyle = style,
                    modifier = Modifier.onFocusChanged { legacyFocused = it.isFocused },
                    decorationBox = { inner -> Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { inner() } },
                )
            }
        }
        if (modernFocused && !selection.collapsed) {
            Surface(Modifier.padding(top = 6.dp), shape = MaterialTheme.shapes.small) {
                BasicText("键盘选区 · ${selection.min}–${selection.max}", Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = style)
            }
        }
    }
    if (ime > 0) {
        Surface(insetModifier.imePadding().padding(bottom = 6.dp), shape = MaterialTheme.shapes.small) {
            val label = if (composition != null) "输入法预编辑" else "键盘避让 · ${ime}px"
            BasicText(label, Modifier.onGloballyPositioned {
                if (height - it.boundsInRoot().bottom + 1f >= ime) logIme("layout=OK ime=$ime")
            }.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun logIme(event: String) {
    OH_LOG_Print(LOG_APP, LOG_INFO, 0u, "RachelOhosProbe", "%{public}s", "PASS harmony-ime pid=${getpid()} $event")
}
