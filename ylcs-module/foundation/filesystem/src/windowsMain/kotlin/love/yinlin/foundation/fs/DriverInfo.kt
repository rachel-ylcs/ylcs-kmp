package love.yinlin.foundation.fs

import kotlinx.cinterop.*
import platform.windows.*

/**
 * 驱动器操作
 */
@OptIn(ExperimentalForeignApi::class)
data class DriverInfo(
    val name: File, // 驱动器路径
    val totalSpace: Long, // 总空间 Byte
    val freeSpace: Long, // 剩余空间 Byte
) {
    companion {
        internal fun getDriversBitmap(): List<Char> {
            var value = GetLogicalDrives()
            val bm: MutableList<Char> = []
            for (i in 0 ..< 26) {
                if ((value and 1U) == 1U) bm += 'A' + i
                value = value shr 1
            }
            return bm
        }

        val entries: List<DriverInfo> get() = memScoped {
            getDriversBitmap().map { ch ->
                val name = "$ch:"
                val data = allocArray<UIntVar>(4)
                GetDiskFreeSpaceW(name, data, data + 1, data + 2, data + 3)
                val m = (data[1] * data[0]).toLong()
                DriverInfo(
                    name = File(name),
                    totalSpace = data[3].toLong() * m,
                    freeSpace = data[2].toLong() * m
                )
            }
        }
    }
}
