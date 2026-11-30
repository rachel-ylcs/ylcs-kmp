package love.yinlin.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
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
import love.yinlin.common.BilibiliManager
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
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.image.Icon
import love.yinlin.compose.ui.image.WebImage
import love.yinlin.compose.ui.layout.HorizontalDivider
import love.yinlin.compose.ui.layout.Pagination
import love.yinlin.compose.ui.layout.PaginationColumn
import love.yinlin.compose.ui.layout.PaginationStaggeredGrid
import love.yinlin.compose.ui.text.SimpleEllipsisText
import love.yinlin.compose.ui.text.Text
import love.yinlin.data.bilibili.Bilibili
import love.yinlin.data.bilibili.BilibiliUser
import love.yinlin.data.bilibili.BilibiliUserInfo
import love.yinlin.extension.DateEx
import love.yinlin.tpl.bilibili.BilibiliAPI

@Stable
class ScreenBilibiliUser(private val userId: String) : Screen() {
    private val provider = RachelStatefulProvider()
    private var currentUser: BilibiliUser? by mutableRefStateOf(null)

    // 动态列表按 offset 翻页，下一页游标由服务端返回
    private val pageDynamics = object : Pagination<Bilibili, String, String?>(
        default = null,
        pageNum = BilibiliAPI.PAGE_SIZE
    ) {
        var cursor: String? = default
        override fun distinctValue(item: Bilibili): String = item.id
        override fun offset(item: Bilibili): String? = cursor
    }

    init {
        land(DataSourceInformation.CommonDownloadDialog)
    }

    private fun onFollowClick(user: BilibiliUserInfo, isFollow: Boolean) {
        val bilibiliUsers = app.config.bilibiliUsers
        if (isFollow) {
            if (!bilibiliUsers.contains { it.id == user.id }) bilibiliUsers += user
        }
        else bilibiliUsers.removeAll { it.id == user.id }
    }

    override val title: String get() = currentUser?.user?.name ?: ""

    override fun initialize() {
        launch {
            supervisorScope {
                val cookie = BilibiliManager.fetchBilibiliCookie() ?: return@supervisorScope

                // 请求个人
                this.launch {
                    currentUser = BilibiliAPI.requestUserInfo(userId, cookie)
                }

                // 请求动态
                this.launch {
                    provider.withLoading { requestNewDynamics() }
                }
            }
        }
    }

    private suspend fun requestNewDynamics(): Boolean {
        val cookie = BilibiliManager.fetchBilibiliCookie() ?: return false
        val [dynamics, offset] = BilibiliAPI.requestUserDynamic(userId, cookie) ?: return false
        pageDynamics.cursor = offset
        pageDynamics.newData(dynamics)
        pageDynamics.canLoading = offset != null
        return dynamics.isNotEmpty()
    }

    private suspend fun requestMoreDynamics() {
        val cookie = BilibiliManager.fetchBilibiliCookie() ?: return
        val offset = pageDynamics.offset ?: return
        val [dynamics, next] = BilibiliAPI.requestUserDynamic(userId, cookie, offset) ?: return
        pageDynamics.cursor = next
        pageDynamics.moreData(dynamics)
        pageDynamics.canLoading = next != null
    }

    @Composable
    private fun UserInfoCard(
        user: BilibiliUser,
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
                source = user.user.avatar,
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
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(Theme.padding.h9),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SimpleEllipsisText(
                            text = user.user.name,
                            style = Theme.typography.v6.bold,
                            color = Theme.color.primary,
                            modifier = Modifier.weight(1f)
                        )
                        SimpleEllipsisText(
                            text = "LV${user.level}",
                            style = Theme.typography.v8,
                            color = LocalColorVariant.current
                        )
                    }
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
                    SimpleEllipsisText(text = "关注 ${user.followNum}")
                    SimpleEllipsisText(text = "粉丝 ${user.fansNum}")
                }

                val official = user.official
                val vipTitle = user.vipTitle
                if (official != null) {
                    SimpleEllipsisText(
                        text = official.title,
                        style = Theme.typography.v8,
                        color = LocalColorVariant.current
                    )
                }
                else if (vipTitle != null) {
                    SimpleEllipsisText(
                        text = vipTitle,
                        style = Theme.typography.v8,
                        color = LocalColorVariant.current
                    )
                }
            }
        }
    }

    private val userInfoLayout = movableComposable { user: BilibiliUser ->
        if (user.background.isNotEmpty()) {
            WebImage(
                source = user.background,
                version = DateEx.TodayLong.toString(),
                modifier = Modifier.fillMaxWidth().aspectRatio(2f),
                contentScale = ContentScale.Crop,
                alpha = 0.75f
            )
        }
        UserInfoCard(
            user = user,
            isFollowed = app.config.bilibiliUsers.contains { it.id == user.user.id },
            onFollowClick = { onFollowClick(user.user, it) },
            modifier = Modifier.fillMaxWidth().padding(Theme.padding.value9)
        )
        if (user.signature.isNotEmpty()) {
            Text(
                text = user.signature,
                style = Theme.typography.v8,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(Theme.padding.value)
            )
        }
        HorizontalDivider(modifier = Modifier.padding(bottom = Theme.padding.v))
    }

    @Composable
    private fun Portrait(manager: BilibiliManager, user: BilibiliUser) {
        PaginationColumn(
            items = pageDynamics.items,
            modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize(),
            key = { it.id },
            canRefresh = false,
            canLoading = pageDynamics.canLoading,
            onLoading = ::requestMoreDynamics,
            header = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    userInfoLayout(user)
                }
            }
        ) { dynamic ->
            with(manager) {
                MessageLayout(
                    modifier = Modifier.fillMaxWidth().padding(Theme.padding.eValue),
                    message = dynamic
                )
            }
        }
    }

    @Composable
    private fun Landscape(manager: BilibiliManager, user: BilibiliUser) {
        Row(modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize()) {
            Column(modifier = Modifier.width(Theme.size.cell1 * 1.25f).fillMaxHeight()) {
                userInfoLayout(user)
            }

            StatefulBox(
                provider = provider,
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                PaginationStaggeredGrid(
                    items = pageDynamics.items,
                    key = { it.id },
                    columns = StaggeredGridCells.Adaptive(Theme.size.cell1),
                    state = rememberLazyStaggeredGridState(),
                    canRefresh = false,
                    canLoading = pageDynamics.canLoading,
                    onLoading = ::requestMoreDynamics,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = Theme.padding.eValue,
                    horizontalArrangement = Arrangement.spacedBy(Theme.padding.e),
                    verticalItemSpacing = Theme.padding.e
                ) { dynamic ->
                    with(manager) {
                        MessageLayout(
                            modifier = Modifier.fillMaxWidth(),
                            message = dynamic
                        )
                    }
                }
            }
        }
    }

    @Composable
    override fun Content() {
        val user = currentUser
        val manager: BilibiliManager = DataSourceInformation.manager(MessageType.Bilibili)
        if (user != null) {
            val deviceType by rememberDeviceType()
            when (deviceType) {
                Device.Type.PORTRAIT -> Portrait(manager = manager, user = user)
                Device.Type.LANDSCAPE, Device.Type.SQUARE -> Landscape(manager = manager, user = user)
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
