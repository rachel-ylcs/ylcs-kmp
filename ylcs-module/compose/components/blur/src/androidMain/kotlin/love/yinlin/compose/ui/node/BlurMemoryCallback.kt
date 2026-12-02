package love.yinlin.compose.ui.node

import android.content.ComponentCallbacks2
import android.content.res.Configuration

internal class BlurMemoryCallback(private val onTrim: () -> Unit) : ComponentCallbacks2 {
    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onLowMemory() = onTrim()

    override fun onTrimMemory(level: Int) {
        if (level < ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN || level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) onTrim()
    }
}
