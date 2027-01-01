package love.yinlin.compose.ui.image

internal class AnimationCursor(private val frameCount: Int, private val repeatCount: Int) {
    var index = 0
        private set

    private var repeats = 0

    fun next(): Int? = when {
        index < frameCount - 1 -> index + 1
        repeatCount !in 0 .. repeats -> 0
        else -> null
    }

    fun advance(index: Int) {
        require(index == next())
        if (index == 0) repeats++
        this.index = index
    }
}
