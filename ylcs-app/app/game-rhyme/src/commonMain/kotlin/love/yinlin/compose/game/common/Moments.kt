package love.yinlin.compose.game.common

import love.yinlin.compose.game.traits.Visible

inline value class Moments private constructor(@PublishedApi internal val items: MutableList<Pair<Long, () -> Visible>>) {
    constructor(momentBuilder: Scope.() -> Unit) : this(Scope().also(momentBuilder).moments)

    inline value class Scope private constructor(internal val moments: MutableList<Pair<Long, () -> Visible>>) {
        internal constructor() : this([])

        fun moment(start: Long, builder: () -> Visible) { moments += start to builder }
    }

    inline fun check(tick: Long, crossinline block: (Visible) -> Unit) {
        if (items.isEmpty()) return
        items.removeAll { [momentTick, visible] ->
            if (tick >= momentTick) {
                block(visible())
                true
            }
            else false
        }
    }
}
