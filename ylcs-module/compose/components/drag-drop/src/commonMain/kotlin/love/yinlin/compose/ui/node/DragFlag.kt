package love.yinlin.compose.ui.node

import androidx.compose.runtime.Stable
import love.yinlin.bit.allFlag

@Stable
class DragFlag private constructor(val value: Int) {
    infix fun and(other: DragFlag): DragFlag = DragFlag(value and other.value)
    infix fun or(other: DragFlag): DragFlag = DragFlag(value or other.value)
    fun hasFlag(flag: DragFlag): Boolean = value.allFlag(flag.value)

    override fun equals(other: Any?): Boolean = (other as? DragFlag)?.value == value
    override fun hashCode(): Int = value

    companion object {
        val File = DragFlag(1)
        val Text = DragFlag(2)
    }
}
