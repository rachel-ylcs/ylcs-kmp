package love.yinlin.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.util.fastMap
import love.yinlin.app
import love.yinlin.common.DouyinManager
import love.yinlin.compose.LocalImmersivePadding
import love.yinlin.compose.Theme
import love.yinlin.compose.image.data.ImageOptions
import love.yinlin.compose.screen.Screen
import love.yinlin.compose.ui.animation.CircleLoading
import love.yinlin.compose.ui.container.RachelStatefulProvider
import love.yinlin.compose.ui.container.StatefulBox
import love.yinlin.compose.ui.container.StatefulStatus
import love.yinlin.compose.ui.floating.Sheet
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.image.Icon
import love.yinlin.compose.ui.image.WebImage
import love.yinlin.compose.ui.input.LoadingTextButton
import love.yinlin.compose.ui.text.Input
import love.yinlin.compose.ui.text.SimpleEllipsisText
import love.yinlin.compose.ui.text.rememberInputState
import love.yinlin.data.douyin.DouyinUserInfo
import love.yinlin.exception.catchingError
import love.yinlin.serialization.parseJsonValue
import love.yinlin.lang.then
import love.yinlin.serialization.toJsonString
import love.yinlin.time.Clock
import love.yinlin.time.TodayNum
import love.yinlin.tpl.douyin.DouyinAPI

@Stable
class ScreenDouyinSettings : Screen() {
    private val provider = RachelStatefulProvider(StatefulStatus.Content)

    private suspend fun refreshLocalUser() {
        val douyinUsers = app.config.douyinUsers

        if (DouyinManager.fetchDouyinCookie() == null) return

        for ([index, user] in douyinUsers.withIndex()) {
            if (user.avatar.isEmpty()) {
                val data = DouyinManager.withDouyinCookie { DouyinAPI.requestUser(user.id, it) }
                if (data != null) douyinUsers[index] = data.user
            }
        }
    }

    override val title: String = "抖音关注"

    override fun initialize() {
        launch {
            refreshLocalUser()
        }
    }

    @Composable
    override fun RowScope.RightActions() {
        Icon(icon = Icons.SwapVert, tip = "备份", onClick = importSheet::open)
    }

    @Composable
    private fun DouyinUserItem(
        user: DouyinUserInfo,
        modifier: Modifier = Modifier,
        onClick: () -> Unit
    ) {
        Row(
            modifier = modifier.clickable(onClick = onClick).padding(Theme.padding.value),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Theme.padding.h9)
        ) {
            if (user.avatar.isEmpty()) CircleLoading.Content()
            else {
                WebImage(
                    source = user.avatar,
                    version = Clock.TodayNum.toString(),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(Theme.size.image9),
                    options = ImageOptions.Circular
                )
            }
            SimpleEllipsisText(user.name)
        }
    }

    @Composable
    override fun Content() {
        StatefulBox(
            provider = provider,
            modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize()
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(Theme.size.cell1),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = app.config.douyinUsers.items,
                    key = { it.id }
                ) {
                    DouyinUserItem(
                        user = it,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { navigate(::ScreenDouyinUser, it.id) }
                    )
                }
            }
        }
    }

    private val importSheet = this land object : Sheet() {
        @Composable
        override fun Content() {
            val state = rememberInputState(maxLines = 6)

            Column(
                modifier = Modifier.fillMaxWidth().padding(Theme.padding.eValue9),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Theme.padding.v)
            ) {
                SimpleEllipsisText(text = "抖音关注数据迁移")
                Input(
                    state = state,
                    hint = "关注列表(JSON格式)",
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    LoadingTextButton(
                        text = "导入(叠加)",
                        icon = Icons.Download,
                        enabled = state.isSafe,
                        onClick = {
                            catchingError {
                                val localUsers = app.config.douyinUsers
                                val items = state.text.parseJsonValue<List<DouyinUserInfo>>()
                                for ((val id, val name, val uid) in items) {
                                    if (!localUsers.contains { it.id == id }) localUsers += DouyinUserInfo(id, name, "", uid)
                                }
                                slot.tip.success("导入成功")
                            }?.then {
                                slot.tip.error("导入格式错误")
                            }
                        }
                    )
                    LoadingTextButton(
                        text = "导出",
                        icon = Icons.Upload,
                        onClick = {
                            catchingError {
                                state.text = app.config.douyinUsers.items.fastMap { (val id, val name, val uid) ->
                                    DouyinUserInfo(id, name, "", uid)
                                }.toJsonString()
                            }?.then {
                                slot.tip.error(it.message ?: "导出失败")
                            }
                        }
                    )
                }
            }
        }
    }
}
