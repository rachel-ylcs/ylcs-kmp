package love.yinlin.compose

import android.app.ComponentCaller
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import love.yinlin.exception.catching
import love.yinlin.exception.cleaning
import love.yinlin.lang.then
import love.yinlin.platform.Fixup
import love.yinlin.platform.StatusBarAutoTheme

abstract class ComposeActivity : ComponentActivity() {
    private val instance by lazy { (application as ComposeApplication).instance }

    final override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        instance.activity = this

        WindowCompat.enableEdgeToEdge(window)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        lifecycleScope.launch {
            instance.initPoolLater(this)
        }

        catching {
            intent?.then(instance::onIntent)
        }

        setContent {
            instance.ComposedLayout {
                Fixup.StatusBarAutoTheme(window, Theme.darkMode)

                instance.Content()
                instance.OverlayContent(this)
            }
        }
    }

    final override fun onDestroy() {
        cleaning(instance::destroyPoolBefore) {
            if (instance.activity === this) instance.activity = null
            super.onDestroy()
        }
    }

    final override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        catching { instance.onIntent(intent) }
    }

    final override fun onNewIntent(intent: Intent, caller: ComponentCaller) {
        super.onNewIntent(intent, caller)
    }
}
