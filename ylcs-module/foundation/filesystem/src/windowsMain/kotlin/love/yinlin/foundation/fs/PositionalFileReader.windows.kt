@file:OptIn(ExperimentalForeignApi::class)

package love.yinlin.foundation.fs

import kotlinx.cinterop.*
import kotlinx.io.IOException
import platform.windows.*

internal actual fun openNativePositionalReader(path: String): PositionalFileReader {
    val handle = CreateFileW(path, GENERIC_READ, (FILE_SHARE_READ or FILE_SHARE_WRITE or FILE_SHARE_DELETE).toUInt(),
        null, OPEN_EXISTING.toUInt(), FILE_ATTRIBUTE_NORMAL.toUInt(), null)
    if (handle == INVALID_HANDLE_VALUE || handle == null) throw IOException("Cannot open file for positional reading: ${GetLastError()}")
    return WindowsFileReader(handle)
}

private class WindowsFileReader(private var handle: HANDLE?) : PositionalFileReader {
    private var cursor = 0L

    override fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int {
        val file = checkNotNull(handle) { "File reader is closed" }
        require(position >= 0 && start in 0 .. end && end <= destination.size)
        if (start == end) return 0
        return memScoped {
            if (position != cursor) {
                val distance = cValue<LARGE_INTEGER> { QuadPart = position }
                if (SetFilePointerEx(file, distance, null, FILE_BEGIN.toUInt()) == FALSE) {
                    throw IOException("Cannot set file position $position: ${GetLastError()}")
                }
                cursor = position
            }
            val count = alloc<DWORDVar>()
            destination.usePinned {
                if (ReadFile(file, it.addressOf(start), (end - start).toUInt(), count.ptr, null) == FALSE) {
                    throw IOException("Cannot read file at position $position: ${GetLastError()}")
                }
            }
            val size = count.value.toInt()
            cursor += size
            if (size == 0) -1 else size
        }
    }

    override fun close() {
        val file = handle ?: return
        handle = null
        CloseHandle(file)
    }
}
