package love.yinlin

import androidx.activity.ComponentActivity
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import love.yinlin.exception.cleaning
import love.yinlin.foundation.media.MusicService
import love.yinlin.foundation.media.lyrics.FloatingLyrics
import love.yinlin.startup.StartupMusicPlayer
import kotlin.reflect.KClass

class RachelMusicService : MusicService(), LifecycleOwner {
    override val audioFocus: Boolean get() = app.config.audioFocus
    override val activityClass: KClass<out ComponentActivity> = MainActivity::class
    override val lifecycle = LifecycleRegistry(this)
    private var floatingLyrics: FloatingLyrics? = null

    override fun onCreate() {
        super.onCreate()
        lifecycle.currentState = Lifecycle.State.RESUMED
        lifecycleScope.launch {
            val player = app.requireClassOrNull<StartupMusicPlayer>() ?: awaitMusicPlayer()
            floatingLyrics = player.floatingLyrics
            player.floatingLyrics.attachService(this@RachelMusicService)
        }
    }

    private suspend fun awaitMusicPlayer(): StartupMusicPlayer = coroutineScope {
        // Service 冷启动时可能还没有 Activity，不能依赖 Activity 启动 Compose 的全局快照通知。
        val changes = Channel<Unit>(Channel.CONFLATED)
        val observer = Snapshot.registerGlobalWriteObserver {
            val _ = changes.trySend(Unit)
        }
        val notifications = launch { for (_: Unit in changes) Snapshot.sendApplyNotifications() }
        cleaning({
            snapshotFlow { app.requireClassOrNull<StartupMusicPlayer>() }.filterNotNull().first()
        }) {
            observer.dispose()
            changes.close()
            notifications.cancel()
        }
    }

    override fun onDestroy() {
        cleaning({
            floatingLyrics?.detachService(this)
        }) {
            floatingLyrics = null
            cleaning({
                lifecycle.currentState = Lifecycle.State.DESTROYED
            }) { super.onDestroy() }
        }
    }
}
