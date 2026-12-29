@file:OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)

package love.yinlin.foundation.compression

import kotlinx.cinterop.*
import platform.harmony.zlib.*

internal typealias ZlibStream = z_stream

internal const val Z_NO_FLUSH = platform.harmony.zlib.Z_NO_FLUSH
internal const val Z_SYNC_FLUSH = platform.harmony.zlib.Z_SYNC_FLUSH
internal const val Z_FINISH = platform.harmony.zlib.Z_FINISH
internal const val Z_OK = platform.harmony.zlib.Z_OK
internal const val Z_STREAM_END = platform.harmony.zlib.Z_STREAM_END
internal const val Z_BUF_ERROR = platform.harmony.zlib.Z_BUF_ERROR
internal const val Z_DATA_ERROR = platform.harmony.zlib.Z_DATA_ERROR
internal const val Z_NEED_DICT = platform.harmony.zlib.Z_NEED_DICT

internal fun initializeZlib(stream: CPointer<ZlibStream>, encode: Boolean): Int {
    val size = sizeOf<ZlibStream>().toInt()
    val version = zlibVersion()
    return if (encode) deflateInit2_(stream, Z_BEST_SPEED, Z_DEFLATED, -15, 8, Z_DEFAULT_STRATEGY, version, size)
    else inflateInit2_(stream, -15, version, size)
}

internal fun processZlib(stream: CPointer<ZlibStream>, mode: Int, encode: Boolean): Int =
    if (encode) deflate(stream, mode) else inflate(stream, mode)

internal fun closeZlib(stream: CPointer<ZlibStream>, encode: Boolean) {
    if (encode) deflateEnd(stream)
    else inflateEnd(stream)
}
