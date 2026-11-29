package love.yinlin.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import love.yinlin.app
import love.yinlin.common.DouyinManager
import love.yinlin.common.MessageType
import love.yinlin.compose.Device
import love.yinlin.compose.LocalColorVariant
import love.yinlin.compose.LocalImmersivePadding
import love.yinlin.compose.Theme
import love.yinlin.compose.bold
import love.yinlin.compose.ds.DataSourceInformation
import love.yinlin.compose.extension.movableComposable
import love.yinlin.compose.extension.mutableRefStateOf
import love.yinlin.compose.image.data.ImageOptions
import love.yinlin.compose.rememberDeviceType
import love.yinlin.compose.screen.Screen
import love.yinlin.compose.ui.animation.CircleLoading
import love.yinlin.compose.ui.container.RachelStatefulProvider
import love.yinlin.compose.ui.container.StatefulBox
import love.yinlin.compose.ui.container.itemKey
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.image.Icon
import love.yinlin.compose.ui.image.WebImage
import love.yinlin.compose.ui.layout.HorizontalDivider
import love.yinlin.compose.ui.text.SimpleEllipsisText
import love.yinlin.compose.ui.text.Text
import love.yinlin.data.douyin.Douyin
import love.yinlin.data.douyin.DouyinUser
import love.yinlin.extension.DateEx
import love.yinlin.tpl.douyin.DouyinAPI

@Stable
class ScreenDouyinUser(private val userId: String) : Screen() {
    private val provider = RachelStatefulProvider()
    private var items: List<Douyin> by mutableRefStateOf([])
    private var currentDouyinUser: DouyinUser? by mutableRefStateOf(null)

    init {
        land(DataSourceInformation.CommonDownloadDialog)
        land(DataSourceInformation.ChoiceDialog)
    }

    private fun onFollowClick(douyinUser: DouyinUser, isFollow: Boolean) {
        val douyinUsers = app.config.douyinUsers
        if (isFollow) {
            if (!douyinUsers.contains { it.id == douyinUser.user.id }) douyinUsers += douyinUser.user
        }
        else douyinUsers.removeAll { it.id == douyinUser.user.id }
    }

    override val title: String = currentDouyinUser?.user?.name ?: ""

    override fun initialize() {
        launch {
            supervisorScope {
                val cookie = DouyinManager.fetchDouyinCookie() ?: return@supervisorScope

                // 请求个人
                this.launch {
                    currentDouyinUser = DouyinAPI.requestUser(userId, cookie)
                }

                // 请求作品
                this.launch {
                    provider.withLoading {
                        val newItems = mutableMapOf<String, Douyin>()
                        newItems += DouyinAPI.requestUserDouyin(userId, cookie)!!.associateBy { it.id }
                        items = newItems.map { it.value }.sortedDescending()
                        newItems.isNotEmpty()
                    }
                }
            }
        }
    }

    @Composable
    private fun UserInfoCard(
        douyinUser: DouyinUser,
        isFollowed: Boolean,
        onFollowClick: (Boolean) -> Unit,
        modifier: Modifier = Modifier
    ) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(Theme.padding.h),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WebImage(
                source = douyinUser.user.avatar,
                version = DateEx.TodayLong.toString(),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(Theme.size.image8),
                options = ImageOptions.Circular
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Theme.padding.v)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SimpleEllipsisText(
                        text = douyinUser.user.name,
                        style = Theme.typography.v6.bold,
                        color = Theme.color.primary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        icon = if (isFollowed) Icons.Favorite else Icons.FavoriteBorder,
                        tip = if (isFollowed) "取消关注" else "关注",
                        color = Theme.color.primary,
                        onClick = { onFollowClick(!isFollowed) }
                    )
                }
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SimpleEllipsisText(text = "作品 ${douyinUser.douyinNum}")
                    SimpleEllipsisText(text = douyinUser.location, color = LocalColorVariant.current)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SimpleEllipsisText(text = "关注 ${douyinUser.followNum}")
                    SimpleEllipsisText(text = "粉丝 ${douyinUser.fansNum}")
                    SimpleEllipsisText(text = "点赞 ${douyinUser.likeNum}")
                }
            }
        }
    }

    private val userInfoLayout = movableComposable { douyinUser: DouyinUser ->
        WebImage(
            source = douyinUser.background,
            version = DateEx.TodayLong.toString(),
            modifier = Modifier.fillMaxWidth().aspectRatio(2f),
            contentScale = ContentScale.Crop,
            alpha = 0.75f
        )
        UserInfoCard(
            douyinUser = douyinUser,
            isFollowed = app.config.douyinUsers.contains { it.id == douyinUser.user.id },
            onFollowClick = { onFollowClick(douyinUser, it) },
            modifier = Modifier.fillMaxWidth().padding(Theme.padding.value9)
        )
        Text(
            text = douyinUser.signature,
            style = Theme.typography.v8,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(Theme.padding.value)
        )
        HorizontalDivider(modifier = Modifier.padding(bottom = Theme.padding.v))
    }

    @Composable
    private fun Portrait(manager: DouyinManager, douyinUser: DouyinUser) {
        LazyColumn(modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize()) {
            itemKey("UserInfoCard") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    userInfoLayout(douyinUser)
                }
            }
            items(items = items, key = { it.id }) { douyin ->
                with(manager) {
                    MessageLayout(
                        modifier = Modifier.fillMaxWidth().padding(Theme.padding.eValue),
                        message = douyin
                    )
                }
            }
        }
    }

    @Composable
    private fun Landscape(manager: DouyinManager, douyinUser: DouyinUser) {
        Row(modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize()) {
            Column(modifier = Modifier.width(Theme.size.cell1 * 1.25f).fillMaxHeight()) {
                userInfoLayout(douyinUser)
            }

            StatefulBox(
                provider = provider,
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(Theme.size.cell1),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = Theme.padding.eValue,
                    horizontalArrangement = Arrangement.spacedBy(Theme.padding.e),
                    verticalItemSpacing = Theme.padding.e
                ) {
                    items(items = items, key = { it.id }) { douyin ->
                        with(manager) {
                            MessageLayout(
                                modifier = Modifier.fillMaxWidth(),
                                message = douyin
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    override fun Content() {
        val douyinUser = currentDouyinUser
        val manager: DouyinManager = DataSourceInformation.manager(MessageType.Douyin)
        if (douyinUser != null) {
            val deviceType by rememberDeviceType()
            when (deviceType) {
                Device.Type.PORTRAIT -> Portrait(manager = manager, douyinUser = douyinUser)
                Device.Type.LANDSCAPE, Device.Type.SQUARE -> Landscape(manager = manager, douyinUser = douyinUser)
            }
        }
        else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircleLoading.Content()
            }
        }
    }
}
