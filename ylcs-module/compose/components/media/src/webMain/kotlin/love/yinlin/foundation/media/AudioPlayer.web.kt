package love.yinlin.foundation.media

import love.yinlin.foundation.PlatformContext

actual fun buildAudioPlayer(context: PlatformContext, onEndListener: () -> Unit): AudioPlayer = WebAudioPlayer(context, onEndListener)
