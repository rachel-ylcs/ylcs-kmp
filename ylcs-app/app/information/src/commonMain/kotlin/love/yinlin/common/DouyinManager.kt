package love.yinlin.common

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import love.yinlin.app
import love.yinlin.compose.ds.DataSourceInformation
import love.yinlin.compose.screen.BasicScreen
import love.yinlin.compose.ui.floating.downloadPhotos
import love.yinlin.compose.ui.floating.downloadVideo
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.icon.Icons2
import love.yinlin.compose.ui.image.NineGrid
import love.yinlin.compose.ui.image.WebImage
import love.yinlin.coroutines.ioContext
import love.yinlin.data.common.ThumbImage
import love.yinlin.data.douyin.Douyin
import love.yinlin.data.douyin.DouyinData
import love.yinlin.data.douyin.DouyinMedia
import love.yinlin.data.information.DataValue
import love.yinlin.data.information.UnifiedData
import love.yinlin.data.information.UnifiedMedia
import love.yinlin.data.information.UnifiedMessage
import love.yinlin.data.information.UnifiedUserInfo
import love.yinlin.extension.then
import love.yinlin.screen.ScreenDouyinDetails
import love.yinlin.screen.ScreenDouyinSettings
import love.yinlin.screen.ScreenDouyinUser
import love.yinlin.screen.ScreenImagePreview
import love.yinlin.screen.ScreenVideo
import love.yinlin.tpl.douyin.DouyinAPI
import love.yinlin.tpl.douyin.DouyinCookie

@Stable
object DouyinManager : MessageManager<Douyin>() {
    override val name: String = "抖音"
    override val icon: ImageVector = Icons2.Douyin
    override val level: APILevel = APILevel.ALPHA

    private var douyinCookie: DouyinCookie? = null

    suspend fun fetchDouyinCookie(): DouyinCookie? {
        val oldCookie = douyinCookie
        if (oldCookie == null) {
            val cookie = DouyinAPI.generateCookie()
            douyinCookie = cookie
            return cookie
        }
        return oldCookie
    }

    private fun resetDouyinCookies() {
        douyinCookie = null
    }

    override suspend fun onNewData(flushContent: () -> Unit): Boolean {
        val users = app.config.douyinUsers.map { it.id }
        if (users.isEmpty()) return false

        val cookie = fetchDouyinCookie()
        items = []
        if (cookie == null) return false

        // 批量更新
        for (id in users) {
            DouyinAPI.requestUserDouyin(id, cookie)?.then { result ->
                items = (items + result).sortedDescending()
                flushContent()
            }
            gridState.requestScrollToItem(0)
        }
        require(items.isNotEmpty()) { resetDouyinCookies() }
        // 抖音只能加载一页，不能Loading
        return false
    }

    override suspend fun onMoreData(): Boolean = false // 不支持

    override fun BasicScreen.openSettings() = navigate(::ScreenDouyinSettings)

    override fun BasicScreen.onMessageClick(message: UnifiedMessage) {
        if (message is Douyin) navigate(::ScreenDouyinDetails, message)
    }

    override fun BasicScreen.onAvatarClick(user: UnifiedUserInfo) {
        navigate(::ScreenDouyinUser, user.id)
    }

    @Composable
    override fun BasicScreen.MessageMediaLayout(modifier: Modifier, medias: List<UnifiedMedia>) {
        NineGrid(
            pics = medias,
            modifier = modifier,
            unique = true,
            onImageClick = { index, _ ->
                navigate(::ScreenImagePreview, medias.map {
                    val image = it as DouyinMedia
                    ThumbImage(image = image.image, source = image.source)
                }, index)
            },
            onVideoClick = { media ->
                val videoList = (media as? DouyinMedia.Video)?.videoList
                when (val videoSize = videoList?.size) {
                    null, 0 -> { }
                    1 -> navigate(::ScreenVideo, videoList[0])
                    else -> {
                        launch {
                            val index = DataSourceInformation.ChoiceDialog.openSuspend(List(videoSize) { "线路${it + 1}" })
                            if (index != null) navigate(::ScreenVideo, videoList[index])
                        }
                    }
                }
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
        if (data is DouyinData) {
            MessageDataFlow(
                modifier = modifier,
                values = remember(data) {
                    [
                        DataValue(title = "点赞", value = data.likeNum.toString(), icon = Icons.ThumbUp),
                        DataValue(title = "评论", value = data.commentNum.toString(), icon = Icons.Comment),
                        DataValue(title = "转发", value = data.repostNum.toString(), icon = Icons.Share),
                        DataValue(title = "收藏", value = data.collectNum.toString(), icon = Icons.Favorite),
                        DataValue(title = "推荐", value = data.recommendNum.toString(), icon = Icons.Star),
                        DataValue(title = "打赏", value = data.admireNum.toString(), icon = Icons.Diamond),
                    ]
                }
            )
        }
    }

    override fun checkExtraData(message: UnifiedMessage): Boolean = message.medias.isNotEmpty()

    @Composable
    override fun BasicScreen.MessageExtraLayout(modifier: Modifier, message: UnifiedMessage) {
        MediaDownloadButton<Douyin>(
            message = message,
            onClick = { douyin ->
                val medias = douyin.medias
                launch(ioContext) {
                    val first = medias[0]
                    if (medias.size == 1 && first is DouyinMedia.Video) DataSourceInformation.CommonDownloadDialog.downloadVideo(first.videoList[0])
                    else DataSourceInformation.CommonDownloadDialog.downloadPhotos(medias.map { it.image })
                }
            }
        )
    }
}
