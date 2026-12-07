package love.yinlin.compose.game.common

import androidx.compose.runtime.Stable

@Stable
interface BlockTime {
    val appearance: Long // 出现点 Status -> Prepare
}
