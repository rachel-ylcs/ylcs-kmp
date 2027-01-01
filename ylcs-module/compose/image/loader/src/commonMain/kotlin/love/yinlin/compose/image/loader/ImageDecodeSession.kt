package love.yinlin.compose.image.loader

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageDecodeContext

@Stable
interface ImageDecodeSession : ImageDecodeContext, AutoCloseable
