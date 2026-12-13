package androidx.compose.ui.platform

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import love.yinlin.platform.harmony.core.HarmonyPasteboard
import love.yinlin.platform.harmony.core.HarmonyUdmfData
import love.yinlin.platform.harmony.core.HarmonyUdmfRecord
import love.yinlin.platform.harmony.core.HarmonyUdsPlainText

private const val PLAIN_TEXT_MIME_TYPE = "text/plain"
private val clipboardWriteLock = SynchronizedObject()

actual class NativeClipboard internal constructor() {
    fun hasText(): Boolean = HarmonyPasteboard.create()?.use { it.hasType(PLAIN_TEXT_MIME_TYPE) } ?: false

    fun getText(): String? = HarmonyPasteboard.create()?.use { pasteboard ->
        if (!pasteboard.hasType(PLAIN_TEXT_MIME_TYPE)) return null
        val result = pasteboard.getData()
        result.data?.use { data ->
            if (result.status != 0) return null
            HarmonyUdsPlainText.create()?.use { text ->
                for (index in 0 ..< data.getRecordCount()) {
                    val record = data.getRecord(index.toUInt()) ?: continue
                    if (record.getPlainText(text) == 0) text.getContent()?.let { return it }
                }
            }
        }
        null
    }

    fun setText(text: String) {
        require('\u0000' !in text) { "OpenHarmony pasteboard plain text cannot contain NUL" }
        synchronized(clipboardWriteLock) {
            checkNotNull(HarmonyPasteboard.create()) { "Could not open the OpenHarmony pasteboard" }.use { pasteboard ->
                val data = HarmonyUdmfData.create()
                val record = HarmonyUdmfRecord.create()
                val entry = HarmonyUdsPlainText.create()
                try {
                    check(data != null && record != null && entry != null) { "Could not allocate OpenHarmony clipboard data" }
                    check(entry.setContent(text) == 0 && record.addPlainText(entry) == 0 &&
                        data.addRecord(record) == 0) { "Could not encode OpenHarmony clipboard text" }
                    check(pasteboard.setData(data) == 0) { "Could not write to the OpenHarmony pasteboard" }
                }
                finally {
                    entry?.destroy()
                    record?.destroy()
                    data?.destroy()
                }
            }
        }
    }

    fun clear() {
        synchronized(clipboardWriteLock) {
            check(HarmonyPasteboard.create()?.use { it.clearData() } == 0) { "Could not clear the OpenHarmony pasteboard" }
        }
    }
}
