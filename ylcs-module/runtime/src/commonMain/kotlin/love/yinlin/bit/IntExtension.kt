@file:Suppress("NOTHING_TO_INLINE")
package love.yinlin.bit

// only in 0 .. 31
inline val Int.bitMask: Int get() = (1 shl this) - 1

inline val Int.clearLowestSetBit: Int get() = this and (this - 1)

inline fun Int.anyFlag(mask: Int): Boolean = (this and mask) != 0

inline fun Int.allFlag(mask: Int): Boolean = (this and mask) == mask
