package love.yinlin.compose.image.loader

import love.yinlin.compose.image.core.ImageDecodeContext

interface ImageDecodeSession : ImageDecodeContext, AutoCloseable
