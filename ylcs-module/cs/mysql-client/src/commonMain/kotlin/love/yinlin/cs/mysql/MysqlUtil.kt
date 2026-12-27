package love.yinlin.cs.mysql

import kotlin.time.Duration

fun values(count: Int): String = if (count > 0) buildString(16) {
    append(" VALUES(")
    repeat(count - 1) { append("?, ") }
    append("?) ")
}
else " VALUES() "

internal fun Duration.mysqlSeconds(): Int = ((this.inWholeNanoseconds.coerceAtLeast(1) - 1) / 1_000_000_000L + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
