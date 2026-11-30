package love.yinlin.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.util.fastMap
import love.yinlin.app
import love.yinlin.common.BilibiliManager
import love.yinlin.compose.LocalImmersivePadding
import love.yinlin.compose.Theme
import love.yinlin.compose.extension.mutableRefStateOf
import love.yinlin.compose.image.data.ImageOptions
import love.yinlin.compose.screen.Screen
import love.yinlin.compose.ui.animation.CircleLoading
import love.yinlin.compose.ui.container.RachelStatefulProvider
import love.yinlin.compose.ui.container.StatefulBox
import love.yinlin.compose.ui.container.StatefulStatus
import love.yinlin.compose.ui.floating.DialogInput
import love.yinlin.compose.ui.floating.Sheet
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.image.Icon
import love.yinlin.compose.ui.image.LoadingIcon
import love.yinlin.compose.ui.image.WebImage
import love.yinlin.compose.ui.input.LoadingTextButton
import love.yinlin.compose.ui.text.Input
import love.yinlin.compose.ui.text.SimpleEllipsisText
import love.yinlin.compose.ui.text.rememberInputState
import love.yinlin.data.bilibili.BilibiliUserInfo
import love.yinlin.extension.DateEx
import love.yinlin.extension.catchingError
import love.yinlin.extension.parseJsonValue
import love.yinlin.extension.then
import love.yinlin.extension.toJsonString
import love.yinlin.tpl.bilibili.BilibiliAPI

@Stable
class ScreenBilibiliSettings : Screen() {
    private val provider = RachelStatefulProvider(StatefulStatus.Content)
    private var isLocal by mutableStateOf(true)
    private var searchResult: List<BilibiliUserInfo> by mutableRefStateOf([])

    private suspend fun refreshLocalUser() {
        val bilibiliUsers = app.config.bilibiliUsers
        val cookie = BilibiliManager.fetchBilibiliCookie() ?: return

        for ([index, user] in bilibiliUsers.withIndex()) {
            if (user.avatar.isEmpty()) {
                val data = BilibiliAPI.requestUserInfo(user.id, cookie)
                if (data != null) bilibiliUsers[index] = data.user
            }
        }

        isLocal = true
    }

    private suspend fun onSearchBilibiliUser() {
        searchDialog.open()?.then { key ->
            provider.withLoading {
                val result = BilibiliAPI.searchUser(key)!!
                searchResult = result
                result.isNotEmpty()
            }
            isLocal = false
        }
    }

    override val title: String get() = if (isLocal) "哔哩哔哩关注" else "搜索结果"

    override fun initialize() {
        launch {
            refreshLocalUser()
        }
    }

    @Composable
    override fun RowScope.LeftActions() {
        if (!isLocal) {
            LoadingIcon(icon = Icons.Clear, tip = "关闭", onClick = ::refreshLocalUser)
        }
    }

    @Composable
    override fun RowScope.RightActions() {
        LoadingIcon(icon = Icons.Search, tip = "搜索", onClick = ::onSearchBilibiliUser)
        if (isLocal) {
            Icon(icon = Icons.SwapVert, tip = "备份", onClick = importSheet::open)
        }
    }

    @Composable
    private fun BilibiliUserItem(
        user: BilibiliUserInfo,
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
                    version = DateEx.TodayLong.toString(),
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
                    items = if (isLocal) app.config.bilibiliUsers.items else searchResult,
                    key = { it.id }
                ) {
                    BilibiliUserItem(
                        user = it,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { navigate(::ScreenBilibiliUser, it.id) }
                    )
                }
            }
        }
    }

    private val searchDialog = this land DialogInput(hint = "输入哔哩哔哩用户昵称关键字", maxLength = 32)

    private val importSheet = this land object : Sheet() {
        @Composable
        override fun Content() {
            val state = rememberInputState(maxLines = 6)

            Column(
                modifier = Modifier.fillMaxWidth().padding(Theme.padding.eValue9),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Theme.padding.v)
            ) {
                SimpleEllipsisText(text = "哔哩哔哩关注数据迁移")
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
                                val localUsers = app.config.bilibiliUsers
                                val items = state.text.parseJsonValue<List<BilibiliUserInfo>>()
                                for ((val id, val name, val avatar) in items) {
                                    if (!localUsers.contains { it.id == id }) localUsers += BilibiliUserInfo(id, name, avatar)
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
                                state.text = app.config.bilibiliUsers.items.fastMap { (val id, val name, val avatar) ->
                                    BilibiliUserInfo(id, name, avatar)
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
