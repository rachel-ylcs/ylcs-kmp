package love.yinlin.compose.ui

internal interface HarmonyWebClient {
    fun event(kind: String, value: String, code: Int, back: Boolean, forward: Boolean)
}

