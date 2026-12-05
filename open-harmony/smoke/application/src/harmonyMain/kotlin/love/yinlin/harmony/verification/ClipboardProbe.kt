@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.experimental.ExperimentalNativeApi::class)
@file:Suppress("DEPRECATION")

package love.yinlin.harmony.verification

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import platform.harmony.pasteboard.*
import platform.harmony.posix.getpid
import platform.harmony.ui.LOG_APP
import platform.harmony.ui.LOG_INFO
import platform.harmony.ui.OH_LOG_Print
import kotlin.native.CName

private const val ProbeClipboardText = "Kotlin · 中文 😀"
private data class PasteAuthorization(val revision: Int, val granted: Boolean)

private val pasteRequests = MutableStateFlow(PasteAuthorization(0, false))

internal enum class ClipboardProbeOutcome(val logValue: String) {
    Pasted("pasted"),
    ReadDenied("write-verified-read-denied"),
    ExistingClipboardPreserved("existing-clipboard-preserved"),
}

private data class ClipboardProbeResult(val outcome: ClipboardProbeOutcome, val pastedText: String? = null)

@CName("rachel_ohos_request_clipboard_paste")
fun rachelOhosRequestClipboardPaste(granted: Boolean) { pasteRequests.update { PasteAuthorization(it.revision + 1, granted) } }

private suspend fun awaitAuthorizedPaste(stage: String): Boolean {
    val previous = pasteRequests.value
    OH_LOG_Print(LOG_APP, LOG_INFO, 0u, "RachelOhosProbe", "%{public}s", "PASS harmony-clipboard-ready pid=${getpid()} stage=$stage")
    return withTimeout(45_000) { pasteRequests.first { it.revision != previous.revision }.granted }
}

@Composable
internal fun ClipboardProbe(run: Boolean, modifier: Modifier, onLaidOut: (ClipboardProbeOutcome) -> Unit) {
    val clipboard = LocalClipboard.current
    val legacyClipboard = LocalClipboardManager.current
    var result by remember { mutableStateOf<ClipboardProbeResult?>(null) }
    LaunchedEffect(run, clipboard, legacyClipboard) {
        if (run) result = verifyClipboard(clipboard, legacyClipboard)
    }
    val verified = result ?: return
    val caption = when (verified.outcome) {
        ClipboardProbeOutcome.Pasted -> "系统剪贴板已粘贴\n${verified.pastedText}"
        ClipboardProbeOutcome.ReadDenied -> "系统剪贴板已写入\n设备未授权读取"
        ClipboardProbeOutcome.ExistingClipboardPreserved -> "系统剪贴板已有内容\n已保留原内容"
    }
    val colors = MaterialTheme.colorScheme
    Surface(modifier.navigationBarsPadding().padding(start = 12.dp, bottom = 6.dp), color = colors.surfaceVariant,
        shape = MaterialTheme.shapes.small) {
        BasicText(caption, Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium.copy(color = colors.onSurfaceVariant),
            onTextLayout = { if (it.lineCount == 2) onLaidOut(verified.outcome) })
    }
}

private suspend fun verifyClipboard(clipboard: Clipboard, legacy: ClipboardManager): ClipboardProbeResult = withContext(Dispatchers.IO) {
    val pasteboard = checkNotNull(OH_Pasteboard_Create())
    try {
        val initialCount = OH_Pasteboard_GetChangeCount(pasteboard)
        val original = if (OH_Pasteboard_HasData(pasteboard)) {
            if (!awaitAuthorizedPaste("snapshot")) return@withContext ClipboardProbeResult(ClipboardProbeOutcome.ExistingClipboardPreserved)
            memScoped {
                val status = alloc<IntVar>()
                checkNotNull(OH_Pasteboard_GetData(pasteboard, status.ptr)) { "Could not preserve the existing emulator clipboard" }
            }
        } else null
        var writtenCount: UInt? = null
        try {
            check(OH_Pasteboard_GetChangeCount(pasteboard) == initialCount) { "The emulator clipboard changed during setup" }
            clipboard.setClipEntry(ClipEntry.withPlainText(ProbeClipboardText))
            writtenCount = OH_Pasteboard_GetChangeCount(pasteboard)
            check(writtenCount != initialCount) { "The system pasteboard did not register the test write" }
            check(OH_Pasteboard_HasType(pasteboard, "text/plain") && legacy.hasText()) { "Missing pasteboard text metadata" }
            check(legacy.getClip()?.clipMetadata?.hasMimeType("text/plain") == true) { "Missing legacy clipboard metadata" }
            if (!awaitAuthorizedPaste("read")) return@withContext ClipboardProbeResult(ClipboardProbeOutcome.ReadDenied)
            val entry = checkNotNull(clipboard.getClipEntry()) { "Compose could not read the pasteboard" }
            check(entry.clipMetadata.hasMimeType("text/*") && !entry.clipMetadata.hasMimeType("image/png")) { "Incorrect Compose clipboard format" }
            val text = checkNotNull(entry.getPlainText())
            check(text == ProbeClipboardText) { "Incorrect Unicode clipboard round trip" }
            ClipboardProbeResult(ClipboardProbeOutcome.Pasted, text)
        }
        finally {
            try {
                if (writtenCount != null && OH_Pasteboard_GetChangeCount(pasteboard) == writtenCount) {
                    val result = if (original == null) OH_Pasteboard_ClearData(pasteboard) else OH_Pasteboard_SetData(pasteboard, original)
                    check(result == 0) { "Could not restore the emulator clipboard" }
                }
            }
            finally {
                original?.let(::OH_UdmfData_Destroy)
            }
        }
    }
    finally {
        OH_Pasteboard_Destroy(pasteboard)
    }
}
