package love.yinlin.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.util.fastForEachIndexed
import love.yinlin.compose.LocalColorVariant
import love.yinlin.compose.Theme
import love.yinlin.compose.bold
import love.yinlin.compose.extension.mutableRefStateOf
import love.yinlin.compose.image.data.ImageOptions
import love.yinlin.compose.screen.BasicScreen
import love.yinlin.compose.ui.container.Surface
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.image.Icon
import love.yinlin.compose.ui.image.NineGrid
import love.yinlin.compose.ui.image.WebImage
import love.yinlin.compose.ui.input.PrimaryTextButton
import love.yinlin.compose.ui.layout.Divider
import love.yinlin.compose.ui.text.SimpleEllipsisText
import love.yinlin.compose.ui.text.Text
import love.yinlin.compose.ui.text.TextIconAdapter
import love.yinlin.data.common.ThumbImage
import love.yinlin.data.information.DataValue
import love.yinlin.data.information.UnifiedData
import love.yinlin.data.information.UnifiedMedia
import love.yinlin.data.information.UnifiedMessage
import love.yinlin.data.information.UnifiedUserInfo
import love.yinlin.screen.ScreenImagePreview
import love.yinlin.screen.ScreenVideo
import love.yinlin.time.Clock
import love.yinlin.time.StandardFormatter
import love.yinlin.time.TodayNum

@Stable
sealed class MessageManager<T : UnifiedMessage> {
    abstract val name: String // 名称
    abstract val icon: ImageVector // 图标
    abstract val level: APILevel // API级别

    abstract suspend fun onNewData(flushContent: () -> Unit): Boolean // 新数据
    abstract suspend fun onMoreData(): Boolean // 更多数据

    abstract fun BasicScreen.openSettings() // 打开设置

    open fun BasicScreen.onMessageClick(message: UnifiedMessage) { } // 点击卡片

    open fun BasicScreen.onAvatarClick(user: UnifiedUserInfo) { } // 点击头像

    open fun convertThumbImage(media: UnifiedMedia): ThumbImage = ThumbImage(media.image, media.image) // 转换图片

    open fun convertVideo(media: UnifiedMedia): String? = null

    open fun BasicScreen.onMediaPictureClick(index: Int, medias: List<UnifiedMedia>) { // 点击媒体图片
        navigate(::ScreenImagePreview, medias.map(::convertThumbImage), index)
    }

    open fun BasicScreen.onMediaVideoClick(media: UnifiedMedia) { // 点击媒体视频
        val video = convertVideo(media)
        if (video != null) navigate(::ScreenVideo, video)
    }

    open fun convertDataValueList(data: UnifiedData): List<DataValue> = [] // 转换数据

    var items: List<T> by mutableRefStateOf([])
        protected set
    val gridState = LazyStaggeredGridState()
    var canLoading by mutableStateOf(false)
        private set

    suspend fun requestNewData(flushContent: () -> Unit): Boolean {
        canLoading = false
        canLoading = onNewData(flushContent)
        gridState.requestScrollToItem(0)
        return items.isNotEmpty()
    }

    suspend fun requestMoreData() {
        canLoading = onMoreData()
    }

    @Composable
    open fun BasicScreen.MessageUserLayout(modifier: Modifier, message: UnifiedMessage) {
        val user = message.user

        Row(
            modifier = modifier.height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Theme.padding.h)
        ) {
            WebImage(
                source = user.avatar,
                version = Clock.TodayNum.toString(),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
                onClick = { onAvatarClick(user) },
                options = ImageOptions.Circular
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Theme.padding.v)
            ) {
                SimpleEllipsisText(
                    modifier = Modifier.fillMaxWidth(),
                    text = user.name,
                    color = Theme.color.primary,
                    style = Theme.typography.v7.bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SimpleEllipsisText(
                        text = StandardFormatter.DateTime.format(message.time) ?: "未知时间",
                        style = Theme.typography.v8,
                        color = LocalColorVariant.current
                    )
                    SimpleEllipsisText(
                        text = message.location,
                        style = Theme.typography.v8,
                        color = LocalColorVariant.current,
                    )
                }
            }
        }
    }

    // 默认文本渲染
    @Composable
    open fun BasicScreen.MessageTextRender(modifier: Modifier, text: String, style: TextStyle) {
        if (text.isBlank()) return

        Text(
            text = text,
            style = style,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
    }

    // 默认图片流
    @Composable
    fun BasicScreen.MessageMediaFlow(modifier: Modifier, medias: List<UnifiedMedia>) {
        FlowRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(Theme.padding.e),
            verticalArrangement = Arrangement.spacedBy(Theme.padding.e)
        ) {
            medias.fastForEachIndexed { index, media ->
                WebImage(
                    source = media.image,
                    modifier = Modifier.size(Theme.size.image6),
                    contentScale = ContentScale.Crop,
                    onClick = { onMediaPictureClick(index, medias) }
                )
            }
        }
    }

    @Composable
    open fun BasicScreen.MessageMediaLayout(modifier: Modifier, medias: List<UnifiedMedia>) {
        NineGrid(
            pics = medias,
            modifier = modifier,
            unique = true,
            onImageClick = { index, _ -> onMediaPictureClick(index, medias) },
            onVideoClick = { media -> onMediaVideoClick(media) }
        ) { contentScale, media, onClick ->
            WebImage(
                source = media.image,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
                onClick = onClick
            )
        }
    }

    // 默认数据流
    @Composable
    open fun BasicScreen.MessageDataBar(modifier: Modifier, data: UnifiedData) {
        FlowRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalArrangement = Arrangement.spacedBy(Theme.padding.v9),
            maxItemsInEachRow = 3
        ) {
            val values = remember(data) { convertDataValueList(data) }
            for (v in values) {
                val [title, value, icon] = v as? DataValue.Instance ?: continue
                TextIconAdapter { idIcon, idText ->
                    Icon(icon = icon, modifier = Modifier.idIcon())
                    SimpleEllipsisText(text = "$title $value", modifier = Modifier.idText())
                }
            }
        }
    }

    open fun checkExtraData(message: UnifiedMessage): Boolean = false

    @Composable
    open fun BasicScreen.MessageExtraLayout(modifier: Modifier, message: UnifiedMessage) { }

    @Composable
    fun BasicScreen.InnerMessageLayout(modifier: Modifier, message: UnifiedMessage) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(Theme.padding.v9)
        ) {
            // 用户信息
            MessageUserLayout(modifier = Modifier.fillMaxWidth(), message = message)

            // 标题
            if (message.title.isNotEmpty()) {
                MessageTextRender(modifier = Modifier.fillMaxWidth(), text = message.title, style = Theme.typography.v6.bold)
            }

            // 内容
            if (message.content.isNotEmpty()) {
                MessageTextRender(modifier = Modifier.fillMaxWidth(), text = message.content, style = Theme.typography.v7)
            }

            // 媒体集
            if (message.medias.isNotEmpty()) {
                MessageMediaLayout(modifier = Modifier.fillMaxWidth(), medias = message.medias)
            }

            // 数据条
            message.data?.let { data ->
                Divider()
                MessageDataBar(modifier = Modifier.fillMaxWidth(), data = data)
            }

            // 拓展栏
            if (checkExtraData(message)) {
                MessageExtraLayout(modifier = Modifier.fillMaxWidth(), message = message)
            }
        }
    }

    @Composable
    fun BasicScreen.MessageLayout(modifier: Modifier, message: UnifiedMessage) {
        Surface(
            modifier = modifier,
            shape = Theme.shape.v3,
            contentPadding = Theme.padding.eValue,
            shadowElevation = Theme.shadow.v3,
            onClick = { onMessageClick(message) }
        ) {
            InnerMessageLayout(modifier = Modifier.fillMaxWidth(), message = message)
        }
    }

    @Composable
    protected inline fun <reified M : UnifiedMessage> BasicScreen.MediaDownloadButton(message: UnifiedMessage, crossinline onClick: BasicScreen.(M) -> Unit) {
        PrimaryTextButton(
            text = "下载",
            icon = Icons.Download,
            onClick = {
                (message as? M)?.let { onClick(it) }
            }
        )
    }
}
