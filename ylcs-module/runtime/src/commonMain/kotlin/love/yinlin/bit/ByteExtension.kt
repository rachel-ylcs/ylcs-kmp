package love.yinlin.bit

inline val Byte.highNibble: Int get() = (toInt() ushr 4) and 0xF

inline val Byte.lowNibble: Int get() = toInt() and 0xF
