package androidx.compose.ui.text.platform

import androidx.compose.ui.text.PlatformStringDelegate

@Suppress("FunctionName")
internal actual fun ActualStringDelegate(): PlatformStringDelegate = IcuStringDelegate()
