package love.yinlin.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import love.yinlin.compose.ds.DataSourceInformation
import love.yinlin.compose.screen.BasicScreen
import love.yinlin.compose.ui.floating.downloadPhotos
import love.yinlin.compose.ui.floating.downloadVideo
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.text.RachelRichText
import love.yinlin.concurrent.Mutex
import love.yinlin.coroutines.ioContext
import love.yinlin.data.common.ThumbImage
import love.yinlin.data.information.DataValue
import love.yinlin.data.information.UnifiedData
import love.yinlin.data.information.UnifiedMedia
import love.yinlin.data.information.UnifiedMessage
import love.yinlin.data.information.UnifiedUserInfo
import love.yinlin.data.weibo.Weibo
import love.yinlin.data.weibo.WeiboData
import love.yinlin.data.weibo.WeiboMedia
import love.yinlin.extension.catchingNull
import love.yinlin.screen.ScreenWebpage
import love.yinlin.screen.ScreenWeiboDetails
import love.yinlin.screen.ScreenWeiboUser
import love.yinlin.tpl.weibo.WeiboAPI
import love.yinlin.tpl.weibo.WeiboCookie
import love.yinlin.tpl.weibo.weiboHtmlToRichString

@Stable
abstract class BasicWeiboManager : MessageManager<Weibo>() {
    companion object {
        private val searchUserMutex = Mutex()

        private val cookieMutex = Mutex()

        private var weiboCookie: WeiboCookie? = null

        suspend fun fetchWeiboCookie(): WeiboCookie {
            weiboCookie?.let { return it }
            return cookieMutex.with {
                weiboCookie ?: WeiboAPI.generateCookie().also { weiboCookie = it }
            }
        }

        internal fun resetWeiboCookie() {
            weiboCookie = null
        }

        internal suspend fun <T : Any> withWeiboCookie(block: suspend (WeiboCookie) -> T?): T? {
            val cookie = fetchWeiboCookie()
            val result = catchingNull { block(cookie) }
            if (result == null) resetWeiboCookie()
            return result
        }
    }

    override fun BasicScreen.onMessageClick(message: UnifiedMessage) {
        if (message is Weibo) navigate(::ScreenWeiboDetails, message)
    }

    override fun BasicScreen.onAvatarClick(user: UnifiedUserInfo) {
        navigate(::ScreenWeiboUser, user.id)
    }

    override fun convertThumbImage(media: UnifiedMedia): ThumbImage {
        val image = media as? WeiboMedia.Image
        return if (image != null) ThumbImage(image.image, image.source)
        else {
            val video = media as WeiboMedia.Video
            ThumbImage(video.image, video.image)
        }
    }

    override fun convertVideo(media: UnifiedMedia): String? = (media as? WeiboMedia.Video)?.video

    override fun convertDataValueList(data: UnifiedData): List<DataValue> = if (data is WeiboData) [
        DataValue(title = "点赞", value = data.likeNum.toString(), icon = Icons.ThumbUp),
        DataValue(title = "评论", value = data.commentNum.toString(), icon = Icons.Comment),
        DataValue(title = "转发", value = data.repostNum.toString(), icon = Icons.Share),
    ] else []

    @Composable
    final override fun BasicScreen.MessageTextRender(modifier: Modifier, text: String, style: TextStyle) {
        if (text.isBlank()) return

        val richString = remember(text) { weiboHtmlToRichString(text) }

        RachelRichText(
            text = richString,
            modifier = modifier,
            overflow = TextOverflow.Ellipsis,
            onLinkClick = {
                ScreenWebpage.navigateFrom(this, it)
            },
            onTopicClick = {
                ScreenWebpage.navigateFrom(this, it)
            },
            onAtClick = { arg ->
                val name = arg.substringAfterLast("/n/")
                if (name.isEmpty()) ScreenWebpage.navigateFrom(this, name)
                else if (searchUserMutex.tryLock()) {
                    launch {
                        val user = catchingNull {
                            withWeiboCookie { WeiboAPI.searchUser(name, it) }?.find { it.name == name }
                        }
                        searchUserMutex.unlock()
                        if (user == null) ScreenWebpage.navigateFrom(this@MessageTextRender, name)
                        else navigate(::ScreenWeiboUser, user.id)
                    }
                }
            }
        )
    }

    override fun checkExtraData(message: UnifiedMessage): Boolean = message.medias.isNotEmpty()

    @Composable
    override fun BasicScreen.MessageExtraLayout(modifier: Modifier, message: UnifiedMessage) {
        MediaDownloadButton<Weibo>(
            message = message,
            onClick = { weibo ->
                val medias = weibo.medias
                launch(ioContext) {
                    val first = medias[0]
                    if (medias.size == 1 && first is WeiboMedia.Video) DataSourceInformation.CommonDownloadDialog.downloadVideo(first.video)
                    else DataSourceInformation.CommonDownloadDialog.downloadPhotos(medias.map { media ->
                        when (media) {
                            is WeiboMedia.Image -> media.source
                            is WeiboMedia.Video -> media.image
                        }
                    })
                }
            }
        )
    }
}
