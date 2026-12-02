package androidx.compose.ui.platform

internal actual fun createPlatformUriHandler(): UriHandler = object : UriHandler {
    override fun openUri(uri: String) {
        throw IllegalArgumentException("OpenHarmony URI launching requires an Ability host")
    }
}
