@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.fs

import kotlinx.cinterop.*
import kotlinx.io.IOException
import platform.windows.*

actual class PositionalFileReader actual constructor(file: File) : AutoCloseable {
    actual val supported: Boolean = file is NativeFile
    // Match the narrow paths used by kotlinx.io for NativeFile operations on MinGW.
    private var handle: HANDLE? = if (supported) CreateFileA(
        lpFileName = file.path,
        dwDesiredAccess = GENERIC_READ,
        dwShareMode = (FILE_SHARE_READ or FILE_SHARE_WRITE or FILE_SHARE_DELETE).toUInt(),
        lpSecurityAttributes = null,
        dwCreationDisposition = OPEN_EXISTING.toUInt(),
        dwFlagsAndAttributes = FILE_ATTRIBUTE_NORMAL.toUInt(),
        hTemplateFile = null
    ) else null

    private var cursor = 0L

    init {
        if (supported && (handle == INVALID_HANDLE_VALUE || handle == null)) throw IOException("Cannot open file for positional reading: ${GetLastError()}")
    }

    actual fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int {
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

    actual override fun close() {
        val file = handle ?: return
        handle = null
        CloseHandle(file)
    }
}
