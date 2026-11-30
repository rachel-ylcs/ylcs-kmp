package love.yinlin.common

import androidx.compose.foundation.layout.fillMaxSize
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
import love.yinlin.compose.ui.image.NineGrid
import love.yinlin.compose.ui.image.WebImage
import love.yinlin.compose.ui.text.RachelRichText
import love.yinlin.data.bilibili.Bilibili
import love.yinlin.data.bilibili.BilibiliData
import love.yinlin.data.bilibili.BilibiliMedia
import love.yinlin.data.common.ThumbImage
import love.yinlin.data.information.DataValue
import love.yinlin.data.information.UnifiedData
import love.yinlin.data.information.UnifiedMedia
import love.yinlin.data.information.UnifiedMessage
import love.yinlin.data.information.UnifiedUserInfo
import love.yinlin.extension.then
import love.yinlin.screen.ScreenBilibiliDetails
import love.yinlin.screen.ScreenBilibiliSettings
import love.yinlin.screen.ScreenBilibiliUser
import love.yinlin.screen.ScreenImagePreview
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

    private var bilibiliCookie: BilibiliCookie? = null

    // 每个用户独立的翻页游标
    private val offsets = mutableMapOf<String, String?>()

    suspend fun fetchBilibiliCookie(): BilibiliCookie? {
        val oldCookie = bilibiliCookie
        if (oldCookie == null) {
            val cookie = BilibiliAPI.generateCookie()
            bilibiliCookie = cookie
            return cookie
        }
        return oldCookie
    }

    private fun resetBilibiliCookies() {
        bilibiliCookie = null
    }

    override suspend fun onNewData(flushContent: () -> Unit): Boolean {
        val users = app.config.bilibiliUsers.map { it.id }
        if (users.isEmpty()) return false

        val cookie = fetchBilibiliCookie()
        items = []
        offsets.clear()
        if (cookie == null) return false

        // 批量更新
        for (id in users) {
            BilibiliAPI.requestUserDynamic(id, cookie)?.then { result ->
                val [newItems, offset] = result
                items = (items + newItems).distinctBy { it.id }.sortedDescending()
                offsets[id] = offset
                flushContent()
            }
            gridState.requestScrollToItem(0)
        }
        require(items.isNotEmpty()) { resetBilibiliCookies() }
        return offsets.any { it.value != null }
    }

    override suspend fun onMoreData(): Boolean {
        val cookie = fetchBilibiliCookie() ?: return false
        val pending = offsets.filter { it.value != null }
        if (pending.isEmpty()) return false

        for ((id, offset) in pending) {
            BilibiliAPI.requestUserDynamic(id, cookie, offset)?.then { result ->
                val [newItems, next] = result
                items = (items + newItems).distinctBy { it.id }.sortedDescending()
                offsets[id] = next
            }
        }
        return offsets.any { it.value != null }
    }

    override fun BasicScreen.openSettings() = navigate(::ScreenBilibiliSettings)

    override fun BasicScreen.onMessageClick(message: UnifiedMessage) {
        if (message is Bilibili) navigate(::ScreenBilibiliDetails, message)
    }

    override fun BasicScreen.onAvatarClick(user: UnifiedUserInfo) {
        navigate(::ScreenBilibiliUser, user.id)
    }

    @Composable
    override fun BasicScreen.MessageTextRender(modifier: Modifier, text: String, style: TextStyle) {
        val richString = remember(text) { bilibiliRichTextToRichString(text) }

        RachelRichText(
            text = richString,
            modifier = modifier,
            overflow = TextOverflow.Ellipsis,
            onLinkClick = { ScreenWebpage.navigateFrom(this, it) },
            onTopicClick = { ScreenWebpage.navigateFrom(this, it) },
            onAtClick = { _ ->

            }
        )
    }

    @Composable
    override fun BasicScreen.MessageMediaLayout(modifier: Modifier, medias: List<UnifiedMedia>) {
        NineGrid(
            pics = medias,
            modifier = modifier,
            unique = true,
            onImageClick = { index, _ ->
                navigate(::ScreenImagePreview, medias.map { ThumbImage(it.image) }, index)
            },
            onVideoClick = { media ->
                // 视频播放需要另外的播放地址接口，这里直接跳转网页播放
                val video = media as? BilibiliMedia.Video
                if (video != null) ScreenWebpage.navigateFrom(this, BilibiliUrl.videoPage(video.bvid))
            }
        ) { contentScale, media, onClick ->
            WebImage(
                source = media.image,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
                onClick = onClick
            )
        }
    }

    @Composable
    override fun BasicScreen.MessageDataBar(modifier: Modifier, data: UnifiedData) {
        if (data is BilibiliData) {
            MessageDataFlow(
                modifier = modifier,
                values = remember(data) {
                    [
                        DataValue(title = "点赞", value = data.likeNum.toString(), icon = Icons.ThumbUp),
                        DataValue(title = "评论", value = data.commentNum.toString(), icon = Icons.Comment),
                        DataValue(title = "转发", value = data.repostNum.toString(), icon = Icons.Share),
                    ] + buildList {
                        if (data.danmakuNum != null) add(DataValue(title = "弹幕", value = data.danmakuNum.toString(), icon = Icons.Commit))
                        if (data.playNum != null) add(DataValue(title = "播放", value = data.playNum.toString(), icon = Icons.Play))
                    }
                }
            )
        }
    }

    override fun checkExtraData(message: UnifiedMessage): Boolean = false
}
