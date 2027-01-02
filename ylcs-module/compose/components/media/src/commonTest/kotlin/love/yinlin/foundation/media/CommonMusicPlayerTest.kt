package love.yinlin.foundation.media

import kotlinx.coroutines.test.runTest
import love.yinlin.annotation.LooseTyped
import love.yinlin.compose.data.media.MediaInfo
import love.yinlin.foundation.PlatformContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

@OptIn(LooseTyped::class)
class CommonMusicPlayerTest {
    private class Player : CommonMusicPlayer(object : MediaMetadataFetcher {
        override val audioFocus = false
        override val interval = 0L
        override val androidMusicServiceClassName = ""
        override fun extractAudioUri(id: String): String? = id.takeUnless { it == "missing" }
        override fun extractCoverUri(id: String): String? = null
        override fun extractLyricUri(id: String): String? = null
        override fun extractMetadata(id: String): MediaInfo? = null
    }) {
        val opened: MutableList<Pair<String, Boolean>> = []
        var stops = 0

        override suspend fun init(context: PlatformContext) {}
        override fun release() {}
        override suspend fun play() {}
        override suspend fun pause() {}
        override suspend fun seekTo(position: Long) {}
        override suspend fun innerStop() { stops++ }
        override suspend fun innerGotoIndex(path: String, playing: Boolean): Boolean {
            opened += path to playing
            currentId = path
            return true
        }
    }

    @Test
    fun nextAndPreviousWrapAndRemovingTheCurrentTailSelectsItsPredecessor() = runTest {
        val player = Player()
        player.prepareMedias(["first", "middle", "last"], startIndex = 2, playing = false)
        player.gotoNext()
        player.gotoPrevious()
        player.removeMedia(2)

        assertEquals(["last" to false, "first" to true, "last" to true, "middle" to true], player.opened)
        assertEquals(["first", "middle"], player.musicList.toList())
        assertEquals("middle", player.currentId)
    }

    @Test
    fun unresolvedAudioStopsTheSessionAndClearsTheQueue() = runTest {
        val player = Player()
        player.prepareMedias(["ready", "missing"], startIndex = 0, playing = true)
        player.gotoNext()

        assertEquals(["ready" to true], player.opened)
        assertEquals(1, player.stops)
        assertFalse(player.isReady)
        assertNull(player.currentId)
    }
}
