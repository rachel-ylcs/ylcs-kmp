package love.yinlin.compose.ui.node

import androidx.compose.runtime.Stable
import love.yinlin.bit.allFlag

@Stable
inline value class DragFlag private constructor(val value: Int) {
    infix fun and(other: DragFlag): DragFlag = DragFlag(value and other.value)
    infix fun or(other: DragFlag): DragFlag = DragFlag(value or other.value)
    fun hasFlag(flag: DragFlag): Boolean = value.allFlag(flag.value)

    companion {
        val File = DragFlag(1)
        val Text = DragFlag(2)
    }
}
