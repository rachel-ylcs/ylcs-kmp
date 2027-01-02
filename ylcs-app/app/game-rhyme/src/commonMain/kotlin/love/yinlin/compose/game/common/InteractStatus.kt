package love.yinlin.compose.game.common

import androidx.compose.runtime.Stable

@Stable
sealed interface InteractStatus {
    val id: Long

    @Stable
    inline value class Down(override val id: Long) : InteractStatus

    @Stable
    inline value class AwaitUp(override val id: Long) : InteractStatus

    @Stable
    inline value class Up(override val id: Long) : InteractStatus
}
