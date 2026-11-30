package love.yinlin.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import love.yinlin.app
import love.yinlin.compose.screen.BasicScreen
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.icon.Icons2
import love.yinlin.compose.ui.text.RachelRichText
import love.yinlin.concurrent.Mutex
import love.yinlin.data.bilibili.Bilibili
import love.yinlin.data.bilibili.BilibiliData
import love.yinlin.data.bilibili.BilibiliMedia
import love.yinlin.data.information.DataValue
import love.yinlin.data.information.UnifiedData
import love.yinlin.data.information.UnifiedMedia
import love.yinlin.data.information.UnifiedMessage
import love.yinlin.data.information.UnifiedUserInfo
import love.yinlin.extension.catchingNull
import love.yinlin.extension.then
import love.yinlin.screen.ScreenBilibiliDetails
import love.yinlin.screen.ScreenBilibiliSettings
import love.yinlin.screen.ScreenBilibiliUser
import love.yinlin.screen.ScreenVideo
import love.yinlin.screen.ScreenWebpage
import love.yinlin.tpl.bilibili.BilibiliAPI
import love.yinlin.tpl.bilibili.BilibiliCookie
import love.yinlin.tpl.bilibili.BilibiliUrl
import love.yinlin.tpl.bilibili.bilibiliRichTextToRichString

@Stable
object BilibiliManager : MessageManager<Bilibili>() {
    override val name: String = "哔哩哔哩"
    override val icon: ImageVector = Icons2.Bilibili
    override val level: APILevel = APILevel.BETA

    private val cookieMutex = Mutex()

    private var bilibiliCookie: BilibiliCookie? = null

    suspend fun fetchBilibiliCookie(): BilibiliCookie? {
        bilibiliCookie?.let { return it }
        return cookieMutex.with {
            bilibiliCookie ?: BilibiliAPI.generateCookie()?.also { bilibiliCookie = it }
        }
    }

    private fun resetBilibiliCookies() {
        bilibiliCookie = null
        BilibiliAPI.invalidateVisitor()
    }

    internal suspend fun <T : Any> withBilibiliCookie(block: suspend (BilibiliCookie) -> T?): T? {
        val cookie = fetchBilibiliCookie() ?: return null
        val result = catchingNull { block(cookie) }
        if (result == null) resetBilibiliCookies()
        return result
    }

    override suspend fun onNewData(flushContent: () -> Unit): Boolean {
        val users = app.config.bilibiliUsers.map { it.id }
        if (users.isEmpty()) return false

        val cookie = fetchBilibiliCookie()

        // 批量更新
        items = []
        if (cookie == null) return false

        for (id in users) {
            withBilibiliCookie { BilibiliAPI.requestUserDynamic(id, it) }?.then { page ->
                items = (items + page.items).distinctBy { it.id }.sortedDescending()
                flushContent()
            }
            gridState.requestScrollToItem(0)
        }
        require(items.isNotEmpty()) { resetBilibiliCookies() }
        // 首页不支持分页，更多动态去用户主页查看
        return false
    }

    override suspend fun onMoreData(): Boolean = false // 不支持

    override fun BasicScreen.openSettings() = navigate(::ScreenBilibiliSettings)

    override fun BasicScreen.onMessageClick(message: UnifiedMessage) {
        if (message is Bilibili) navigate(::ScreenBilibiliDetails, message)
    }

    override fun BasicScreen.onAvatarClick(user: UnifiedUserInfo) {
        navigate(::ScreenBilibiliUser, user.id)
    }

    override fun BasicScreen.onMediaVideoClick(media: UnifiedMedia) {
        val video = media as? BilibiliMedia.Video ?: return
        val screen = this
        launch {
            val url = withBilibiliCookie { BilibiliAPI.requestVideoPlayUrl(video.bvid, it) }
            if (url != null) screen.navigate(::ScreenVideo, url)
            else ScreenWebpage.navigateFrom(screen, BilibiliUrl.videoPage(video.bvid))
        }
    }

    override fun convertDataValueList(data: UnifiedData): List<DataValue> = if (data is BilibiliData) [
        DataValue(title = "点赞", value = data.likeNum.toString(), icon = Icons.ThumbUp),
        DataValue(title = "评论", value = data.commentNum.toString(), icon = Icons.Comment),
        DataValue(title = "转发", value = data.repostNum.toString(), icon = Icons.Share),
        if (data.danmakuNum != null) DataValue(title = "弹幕", value = data.danmakuNum.toString(), icon = Icons.Commit) else DataValue.Empty,
        if (data.playNum != null) DataValue(title = "播放", value = data.playNum.toString(), icon = Icons.Play) else DataValue.Empty
    ] else []

    @Composable
    override fun BasicScreen.MessageTextRender(modifier: Modifier, text: String, style: TextStyle) {
        if (text.isBlank()) return

        val richString = remember(text) { bilibiliRichTextToRichString(text) }

        RachelRichText(
            text = richString,
            modifier = modifier,
            overflow = TextOverflow.Ellipsis,
            onLinkClick = { ScreenWebpage.navigateFrom(this, it) },
            onTopicClick = { ScreenWebpage.navigateFrom(this, it) },
            onAtClick = { _ ->
                // TODO: bilibili at
            }
        )
    }

    override fun checkExtraData(message: UnifiedMessage): Boolean = false
}
