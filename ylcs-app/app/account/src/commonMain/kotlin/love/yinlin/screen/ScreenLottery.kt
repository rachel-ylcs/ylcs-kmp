package love.yinlin.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import love.yinlin.app
import love.yinlin.compose.LocalImmersivePadding
import love.yinlin.compose.Theme
import love.yinlin.compose.bold
import love.yinlin.compose.extension.mutableRefStateOf
import love.yinlin.compose.screen.Screen
import love.yinlin.compose.ui.container.Surface
import love.yinlin.compose.ui.input.PrimaryButton
import love.yinlin.compose.ui.input.SecondaryTextButton
import love.yinlin.compose.ui.text.Text
import love.yinlin.cs.ApiLotteryList
import love.yinlin.cs.request
import love.yinlin.data.rachel.lottery.LotteryState
import love.yinlin.data.rachel.lottery.LotterySummary
import love.yinlin.extension.DateEx
import love.yinlin.time.Clock
import love.yinlin.time.toLocalDateTime

internal fun lotteryDate(time: Long): String = time.toLocalDateTime?.let(DateEx.Formatter.standardDateTime::format) ?: "—"

internal fun lotteryStatus(state: LotteryState, deadlineReached: Boolean): String = when (state) {
    LotteryState.OPEN -> if (deadlineReached) "报名已截止 · 待开奖" else "报名中"
    LotteryState.DRAWN -> "已开奖"
    LotteryState.CANCELLED -> "已取消"
}

@Stable
class ScreenLottery : Screen() {
    override val title: String = "福利抽奖"

    private var activities by mutableRefStateOf<List<LotterySummary>?>(null)
    private var loading by mutableRefStateOf(false)

    private suspend fun refresh() {
        if (loading) return
        loading = true
        try {
            ApiLotteryList.request { activities = it }.errorTip
        } finally {
            loading = false
        }
    }

    @Composable
    override fun Content() {
        LaunchedEffect(Unit) { refresh() }
        val profile = app.config.userProfile
        val list = activities
        LazyColumn(
            modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize(),
            contentPadding = Theme.padding.eValue,
            verticalArrangement = Arrangement.spacedBy(Theme.padding.e),
        ) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Theme.padding.h)) {
                    SecondaryTextButton("刷新", enabled = !loading, onClick = { launch { refresh() } })
                    if (profile != null && profile.hasPrivilegeVIPAccount) {
                        PrimaryButton("发布抽奖", onClick = { navigate(::ScreenLotteryPublish) })
                    }
                }
            }
            if (list.isNullOrEmpty()) {
                item { Text(if (loading) "正在获取抽奖活动…" else if (list == null) "获取失败，请刷新重试" else "暂无抽奖活动") }
            }
            if (list != null) {
                items(list, key = { it.id }) { activity ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = Theme.shape.v3,
                        contentPadding = Theme.padding.eValue,
                        onClick = { navigate(::ScreenLotteryDetail, activity.id) },
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(Theme.padding.v)) {
                            Text(activity.title, style = Theme.typography.v6.bold)
                            Text(lotteryStatus(activity.state, Clock.CurrentLong >= activity.deadline))
                            Text("报名截止 ${lotteryDate(activity.deadline)}")
                        }
                    }
                }
            }
        }
    }
}
