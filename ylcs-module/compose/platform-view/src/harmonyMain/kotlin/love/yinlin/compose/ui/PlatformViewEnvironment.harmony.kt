package love.yinlin.compose.ui

import love.yinlin.foundation.PlatformContextProvider

class PlatformViewEnvironment internal constructor(
    val surfaceId: String,
    val context: PlatformContextProvider,
    val onNativeFocus: () -> Unit,
)
