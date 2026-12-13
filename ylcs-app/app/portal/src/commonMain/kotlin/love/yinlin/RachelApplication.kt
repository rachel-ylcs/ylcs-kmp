package love.yinlin

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import love.yinlin.compose.screen.ScreenManager
import love.yinlin.data.music.PlatformMusicType
import love.yinlin.extension.then
import love.yinlin.foundation.PlatformContext
import love.yinlin.screen.*
import love.yinlin.startup.StartupMusicPlayer
import love.yinlin.uri.Scheme
import love.yinlin.uri.Uri

@Stable
abstract class RachelApplication(context: PlatformContext) : AbstractRachelApplication(context) {
    val musicPlayer by startupLazy(StartupMusicPlayer.Factory())

    @Composable
    override fun Content() {
        ScreenManager.Navigation<ScreenMain>(
            modifier = Modifier.fillMaxSize(),
            deeplink = this
        ) {
            // portal
            screen(::ScreenMain)

            // account
            screen(::ScreenSettings)
            screen(::ScreenLogin)
            screen(::ScreenUser)
            screen(::ScreenMail)
            screen(::ScreenAdmin)
            screen(::ScreenLottery)
            screen(::ScreenLotteryDetail)
            screen(::ScreenLotteryPublish)

            // activity
            screen(::ScreenActivityDetails)
            screen(::ScreenActivityLink)
            screen(::ScreenModifyActivity)

            // information
            screen(::ScreenInformation)
            screen(::ScreenWeiboSettings)
            screen(::ScreenWeiboAlbum)
            screen(::ScreenWeiboDetails)
            screen(::ScreenWeiboUser)
            screen(::ScreenChaohuaSettings)
            screen(::ScreenDouyinSettings)
            screen(::ScreenDouyinDetails)
            screen(::ScreenDouyinUser)
            screen(::ScreenRedBookSettings)
            screen(::ScreenBilibiliSettings)
            screen(::ScreenBilibiliDetails)
            screen(::ScreenBilibiliUser)

            // music
            screen(::ScreenAccompaniment)
            screen(::ScreenCreateMusic)
            screen(::ScreenImportMusic)
            screen(::ScreenLyricsEditor)
            screen(::ScreenLyricsSettings)
            screen(::ScreenModCenter)
            screen(::ScreenMusic)
            screen(::ScreenMusicDetails, key = "ScreenMusicDetails")
            screen(::ScreenMusicLibrary)
            screen(::ScreenPlatformMusic)
            screen(::ScreenPlaylistLibrary)

            // photo
            screen(::ScreenPhotoAlbum)

            // radio
            screen(::ScreenRadio)

            // community
            screen(::ScreenAddTopic)
            screen(::ScreenCommunity)
            screen(::ScreenFollows)
            screen(::ScreenTopic)
            screen(::ScreenUserCard, "ScreenUserCard")

            // world
            screen(::ScreenWorld)
            screen(::ScreenConcert)
            screen(::ScreenConcertEditor)

            // game
            screen(::ScreenGame)
            screen(::ScreenCreateGame)
            screen(::ScreenGameHall)
            screen(::ScreenGameHistory)
            screen(::ScreenGameRecordHistory)
            screen(::ScreenPlayGame)

            screen(::ScreenGuessLyrics)
            screen(::ScreenRhyme)

            // viewer
            screen(::ScreenTest)
            screen(::ScreenImagePreview)
            screen(::ScreenWebpage)
            screen(::ScreenVideo)
        }
    }

    override fun onDeepLink(manager: ScreenManager, uri: Uri) {
        when (uri.scheme) {
            Scheme.File, Scheme.Content -> manager.navigate(::ScreenImportMusic, uri)
            Scheme.Rachel -> {
                when (uri.path) {
                    "/openProfile" -> {
                        uri.params["uid"]?.toIntOrNull()?.then { uid ->
                            manager.navigate(::ScreenUserCard, uid)
                        }
                    }
                    "/openSong" -> {
                        uri.params["id"]?.then { id ->
                            manager.navigate(::ScreenMusicDetails, id)
                        }
                    }
                }
            }
            Scheme.QQMusic -> manager.navigate(::ScreenPlatformMusic, uri.copy(scheme = Scheme.Https), PlatformMusicType.QQMusic)
            Scheme.NetEaseCloud -> manager.navigate(::ScreenPlatformMusic, uri.copy(scheme = Scheme.Https), PlatformMusicType.NetEaseCloud)
        }
    }
}
