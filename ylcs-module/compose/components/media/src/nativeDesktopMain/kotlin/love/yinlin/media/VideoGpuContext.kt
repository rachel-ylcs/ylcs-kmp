package love.yinlin.media

import org.jetbrains.skia.DirectContext

expect object VideoGpuContext {
    val native: DirectContext?
}
