package love.yinlin.platform.native.resources

import kotlinx.cinterop.*

@OptIn(ExperimentalForeignApi::class)
class NativeResourceView internal constructor(
    val size: Int,
    @PublishedApi internal val pointer: CPointer<ByteVar>,
) {
    inline val bytes: ByteArray get() = pointer.readBytes(size)

    operator fun get(index: Int): Byte {
        if (index !in 0 ..< size) throw IndexOutOfBoundsException("Index $index out of bounds for resource of size $size")
        return pointer[index]
    }

    @ExperimentalForeignApi
    inline fun <T> unsafe(block: (CPointer<ByteVar>, Int) -> T): T = block(pointer, size)
}
