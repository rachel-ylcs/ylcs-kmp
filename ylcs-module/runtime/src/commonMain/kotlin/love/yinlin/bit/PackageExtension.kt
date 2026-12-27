@file:Suppress("NOTHING_TO_INLINE")
package love.yinlin.bit

import kotlin.jvm.JvmName

inline infix fun Int.pack(low: Int): Long = (this.toLong() shl 32) or (low.toLong() and 0xFFFFFFFF)

@JvmName("Long2Int")
inline fun <R> Long.unpack(block: (Int, Int) -> R) = block(highInt, lowInt)

inline infix fun UInt.pack(low: UInt): Long = (this.toLong() shl 32) or (low.toLong() and 0xFFFFFFFF)

@JvmName("Long2UInt")
inline fun <R> Long.unpack(block: (UInt, UInt) -> R) = block(highUInt, lowUInt)

inline infix fun Float.pack(low: Float): Long = (this.toRawBits().toLong() shl 32) or (low.toRawBits().toLong() and 0xFFFFFFFF)

@JvmName("Long2Float")
inline fun <R> Long.unpack(block: (Float, Float) -> R) = block(highFloat, lowFloat)

inline infix fun Short.pack(low: Short): Int = (this.toInt() shl 16) or (low.toInt() and 0xFFFF)

@JvmName("Int2Short")
inline fun <R> Int.unpack(block: (Short, Short) -> R) = block(highShort, lowShort)

inline infix fun UShort.pack(low: UShort): Int = (this.toInt() shl 16) or (low.toInt() and 0xFFFF)

@JvmName("Int2UShort")
inline fun <R> Int.unpack(block: (UShort, UShort) -> R) = block(highUShort, lowUShort)

inline infix fun Char.pack(low: Char): Int = (this.code shl 16) or (low.code and 0xFFFF)

@JvmName("Int2Char")
inline fun <R> Int.unpack(block: (Char, Char) -> R) = block(highChar, lowChar)

inline fun Byte.pack(low1: Byte, low2: Byte, low3: Byte): Int = (this.toUByte().toInt() shl 24) or (low1.toUByte().toInt() shl 16) or (low2.toUByte().toInt() shl 8) or low3.toUByte().toInt()

@JvmName("Int2Byte")
inline fun <R> Int.unpack(block: (Byte, Byte, Byte, Byte) -> R) = block(byte3, byte2, byte1, byte0)

inline fun UByte.pack(low1: UByte, low2: UByte, low3: UByte): Int = (this.toInt() shl 24) or (low1.toInt() shl 16) or (low2.toInt() shl 8) or low3.toInt()

@JvmName("Int2UByte")
inline fun <R> Int.unpack(block: (UByte, UByte, UByte, UByte) -> R) = block(ubyte3, ubyte2, ubyte1, ubyte0)

inline infix fun Byte.pack(low: Byte): Short = ((this.toInt() shl 8) or (low.toInt() and 0xFF)).toShort()

@JvmName("Short2Byte")
inline fun <R> Short.unpack(block: (Byte, Byte) -> R) = block(highByte, lowByte)

inline infix fun UByte.pack(low: UByte): Short = ((this.toInt() shl 8) or low.toInt()).toShort()

@JvmName("Short2UByte")
inline fun <R> Short.unpack(block: (UByte, UByte) -> R) = block(highUByte, lowUByte)

inline val Long.highInt: Int get() = (this shr 32).toInt()

inline val Long.lowInt: Int get() = (this and 0xFFFFFFFF).toInt()

inline val Long.highUInt: UInt get() = highInt.toUInt()

inline val Long.lowUInt: UInt get() = lowInt.toUInt()

inline val Long.highFloat: Float get() = Float.fromBits(highInt)

inline val Long.lowFloat: Float get() = Float.fromBits(lowInt)

inline val Int.highShort: Short get() = (this shr 16).toShort()

inline val Int.lowShort: Short get() = (this and 0xFFFF).toShort()

inline val Int.highUShort: UShort get() = highShort.toUShort()

inline val Int.lowUShort: UShort get() = lowShort.toUShort()

inline val Int.highChar: Char get() = (this ushr 16).toChar()

inline val Int.lowChar: Char get() = (this and 0xFFFF).toChar()

inline val Int.byte3: Byte get() = (this shr 24).toByte()

inline val Int.byte2: Byte get() = (this shr 16).toByte()

inline val Int.byte1: Byte get() = (this shr 8).toByte()

inline val Int.byte0: Byte get() = this.toByte()

inline val Int.ubyte3: UByte get() = byte3.toUByte()

inline val Int.ubyte2: UByte get() = byte2.toUByte()

inline val Int.ubyte1: UByte get() = byte1.toUByte()

inline val Int.ubyte0: UByte get() = byte0.toUByte()

inline val Short.highByte: Byte get() = (this.toInt() shr 8).toByte()

inline val Short.lowByte: Byte get() = this.toByte()

inline val Short.highUByte: UByte get() = highByte.toUByte()

inline val Short.lowUByte: UByte get() = lowByte.toUByte()
