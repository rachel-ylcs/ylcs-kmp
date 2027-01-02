package love.yinlin.compose.image.decoder

internal expect object BitmapRuntime {
    suspend fun await()
}
