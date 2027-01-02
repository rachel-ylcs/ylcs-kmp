package love.yinlin.foundation.media

import org.jetbrains.skia.DirectContext
import org.jetbrains.skiko.currentDirect3DContext

actual object VideoGpuContext {
    actual val native: DirectContext? get() = currentDirect3DContext
}
