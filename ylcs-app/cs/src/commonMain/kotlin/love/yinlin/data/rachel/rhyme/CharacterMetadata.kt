package love.yinlin.data.rachel.rhyme

import androidx.compose.runtime.Stable
import kotlin.math.roundToInt

@Stable
interface CharacterMetadata {
    val description: String

    @Stable
    inline value class MInt(val value: Int) : CharacterMetadata {
        override val description: String get() = value.toString()
    }

    @Stable
    inline value class MFloat(val value: Float) : CharacterMetadata {
        override val description: String get() = value.toString()
    }

    @Stable
    inline value class MString(override val description: String) : CharacterMetadata

    @Stable
    inline value class MPercent(val value: Float) : CharacterMetadata {
        override val description: String get() = "${(value * 100).roundToInt()}%"
    }
}
