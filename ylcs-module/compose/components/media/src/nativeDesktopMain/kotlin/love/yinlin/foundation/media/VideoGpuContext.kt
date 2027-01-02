package love.yinlin.foundation.media

import org.jetbrains.skia.DirectContext

expect object VideoGpuContext {
    val native: DirectContext?
}
