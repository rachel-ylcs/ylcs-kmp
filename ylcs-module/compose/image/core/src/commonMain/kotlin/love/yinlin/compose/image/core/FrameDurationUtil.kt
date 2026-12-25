package love.yinlin.compose.image.core

fun normalizedFrameDuration(milliseconds: Int): Int = if (milliseconds < 20) 100 else milliseconds
