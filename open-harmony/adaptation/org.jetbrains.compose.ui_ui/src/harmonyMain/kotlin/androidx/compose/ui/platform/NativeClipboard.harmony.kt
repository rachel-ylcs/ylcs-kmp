@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package androidx.compose.ui.platform

import cnames.structs.OH_Pasteboard
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import platform.harmony.pasteboard.*

private const val PlainTextMimeType = "text/plain"
private val clipboardWriteLock = SynchronizedObject()

actual class NativeClipboard internal constructor() {
    fun hasText(): Boolean = withPasteboard { OH_Pasteboard_HasType(it, PlainTextMimeType) } ?: false

    fun getText(): String? = withPasteboard { pasteboard ->
        if (!OH_Pasteboard_HasType(pasteboard, PlainTextMimeType)) return@withPasteboard null
        memScoped {
            val status = alloc<IntVar>()
            val data = OH_Pasteboard_GetData(pasteboard, status.ptr) ?: return@memScoped null
            try {
                if (status.value != 0) return@memScoped null
                val text = OH_UdsPlainText_Create() ?: return@memScoped null
                try {
                    for (index in 0 ..< OH_UdmfData_GetRecordCount(data)) {
                        val record = OH_UdmfData_GetRecord(data, index.toUInt()) ?: continue
                        if (OH_UdmfRecord_GetPlainText(record, text) == 0) {
                            OH_UdsPlainText_GetContent(text)?.toKString()?.let { return@memScoped it }
                        }
                    }
                    null
                }
                finally {
                    OH_UdsPlainText_Destroy(text)
                }
            }
            finally {
                OH_UdmfData_Destroy(data)
            }
        }
    }

    fun setText(text: String) {
        require('\u0000' !in text) { "OpenHarmony pasteboard plain text cannot contain NUL" }
        synchronized(clipboardWriteLock) {
            checkNotNull(withPasteboard { pasteboard ->
                val data = OH_UdmfData_Create()
                val record = OH_UdmfRecord_Create()
                val entry = OH_UdsPlainText_Create()
                try {
                    check(data != null && record != null && entry != null) { "Could not allocate OpenHarmony clipboard data" }
                    check(OH_UdsPlainText_SetContent(entry, text) == 0 && OH_UdmfRecord_AddPlainText(record, entry) == 0 &&
                        OH_UdmfData_AddRecord(data, record) == 0) { "Could not encode OpenHarmony clipboard text" }
                    check(OH_Pasteboard_SetData(pasteboard, data) == 0) { "Could not write to the OpenHarmony pasteboard" }
                }
                finally {
                    entry?.let(::OH_UdsPlainText_Destroy)
                    record?.let(::OH_UdmfRecord_Destroy)
                    data?.let(::OH_UdmfData_Destroy)
                }
            }) { "Could not open the OpenHarmony pasteboard" }
        }
    }

    fun clear() {
        synchronized(clipboardWriteLock) {
            check(withPasteboard { OH_Pasteboard_ClearData(it) } == 0) { "Could not clear the OpenHarmony pasteboard" }
        }
    }

    private inline fun <T> withPasteboard(block: (CPointer<OH_Pasteboard>) -> T): T? {
        val pasteboard = OH_Pasteboard_Create() ?: return null
        try {
            return block(pasteboard)
        }
        finally {
            OH_Pasteboard_Destroy(pasteboard)
        }
    }
}
