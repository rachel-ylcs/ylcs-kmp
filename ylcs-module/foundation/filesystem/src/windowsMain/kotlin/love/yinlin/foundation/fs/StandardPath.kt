package love.yinlin.foundation.fs

import kotlinx.cinterop.*
import platform.windows.*

/**
 * 标准目录
 */
@OptIn(ExperimentalForeignApi::class)
enum class StandardPath(val code: Int) {
    Desktop(0x0000),
    Documents(0x0005),
    Music(0x000D),
    Video(0x000E),
    Fonts(0x0014),
    AppData(0x001A),
    Windows(0x0024),
    System(0x0025),
    ProgramFiles(0x0026),
    Picture(0x0027),

    Running(0x1211),
    Temp(0x1213);

    val path: String get() = memScoped {
        val buffer = allocArray<UShortVar>(MAX_PATH)
        when (this@StandardPath) {
            Running -> GetModuleFileNameW(null, buffer, MAX_PATH.convert())
            Temp -> GetTempPathW(MAX_PATH.convert(), buffer)
            else -> SHGetSpecialFolderPathW(null, buffer, code, FALSE)
        }
        buffer.toKString()
    }
}
