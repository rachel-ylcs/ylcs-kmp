package love.yinlin.extension

// Bit Cast

fun merge64(v1: Int, v2: Int): Long = (v1.toLong() shl 32) or (v2.toLong() and 0xFFFFFFFF)
fun merge64(v1: UInt, v2: UInt): Long = (v1.toLong() shl 32) or (v2.toLong() and 0xFFFFFFFF)
fun merge64(v1: Float, v2: Float): Long = (v1.toRawBits().toLong() shl 32) or (v2.toRawBits().toLong() and 0xFFFFFFFF)
val Long.int1: Int get() = (this shr 32).toInt()
val Long.int2: Int get() = (this and 0xFFFFFFFF).toInt()
val Long.uint1: UInt get() = this.int1.toUInt()
val Long.uint2: UInt get() = this.int2.toUInt()
val Long.float1: Float get() = Float.fromBits((this shr 32).toInt())
val Long.float2: Float get() = Float.fromBits((this and 0xFFFFFFFF).toInt())

