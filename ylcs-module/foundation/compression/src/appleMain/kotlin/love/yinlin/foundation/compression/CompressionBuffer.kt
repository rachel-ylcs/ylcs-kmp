package love.yinlin.foundation.compression

import kotlinx.cinterop.*

@OptIn(ExperimentalForeignApi::class)
internal typealias CompressionBuffer = CFunction<(CPointer<ByteVar>, ULong, CPointer<ByteVar>, ULong, COpaquePointer?, UInt) -> ULong>
