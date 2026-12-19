package love.yinlin.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import love.yinlin.app
import love.yinlin.compose.LocalImmersivePadding
import love.yinlin.compose.Theme
import love.yinlin.compose.extension.mutableRefStateOf
import love.yinlin.compose.screen.ClearPolicy
import love.yinlin.compose.screen.CreatePolicy
import love.yinlin.compose.screen.Screen
import love.yinlin.compose.ui.input.PrimaryButton
import love.yinlin.compose.ui.input.SecondaryTextButton
import love.yinlin.compose.ui.text.Input
import love.yinlin.compose.ui.text.InputState
import love.yinlin.compose.ui.text.Text
import love.yinlin.cs.ApiLotteryPublish
import love.yinlin.cs.request
import love.yinlin.data.rachel.lottery.LotteryPrize
import love.yinlin.data.rachel.lottery.LotteryPublished
import love.yinlin.data.rachel.lottery.LotteryRules
import love.yinlin.extension.DateEx
import love.yinlin.time.Clock
import love.yinlin.time.toLong

@Stable
class ScreenLotteryPublish : Screen() {
    override val title: String = "发布抽奖"

    private val eventTitle = InputState(maxLength = LotteryRules.MAX_TITLE)
    private val description = InputState(maxLength = LotteryRules.MAX_DESCRIPTION, maxLines = 5, minLines = 2)
    private val deadline = InputState(maxLength = 19)
    private val minLevel = InputState(initText = "1", maxLength = 10)
    private val minCoin = InputState(initText = "0", maxLength = 10)
    private val prizes = mutableStateListOf(PrizeInput())
    private var submitting by mutableRefStateOf(false)
    private var published by mutableRefStateOf<LotteryPublished?>(null)

    @Stable
    private class PrizeInput {
        val name = InputState(maxLength = LotteryRules.MAX_PRIZE_NAME)
        val count = InputState(initText = "1", maxLength = 4)
    }

    private fun publish() {
        if (submitting || published != null) return
        val end = DateEx.Formatter.standardDateTime.parse(deadline.text.trim())?.toLong
        if (end == null || end <= Clock.CurrentLong) {
            slot.tip.warning("请输入晚于当前时间的截止时间，格式为 YYYY-MM-DD HH:mm:ss")
            return
        }
        val rules = LotteryRules(
            title = eventTitle.text.trim(),
            description = description.text.trim(),
            deadline = end,
            minLevel = minLevel.text.trim().toIntOrNull() ?: 0,
            minCoin = minCoin.text.trim().toIntOrNull() ?: -1,
            prizes = prizes.map { LotteryPrize(it.name.text.trim(), it.count.text.trim().toIntOrNull() ?: 0) },
        )
        if (!rules.isValid) {
            slot.tip.warning("请填写标题、有效的参与条件及奖品，奖品总数最多 ${LotteryRules.MAX_SLOTS} 件")
            return
        }
        submitting = true
        launch {
            try {
                if (slot.confirm.open(content = "发布后立即开放报名，活动规则和奖品将固定。确认发布？")) {
                    ApiLotteryPublish.request(app.config.userToken, rules) { published = it }.errorTip
                }
            } finally {
                submitting = false
            }
        }
    }

    @Composable
    override fun Content() {
        val profile = app.config.userProfile
        val result = published
        Column(
            modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(Theme.padding.eValue),
            verticalArrangement = Arrangement.spacedBy(Theme.padding.v9),
        ) {
            if (profile == null || !profile.hasPrivilegeVIPAccount) {
                Text("没有抽奖管理权限")
                return@Column
            }
            if (result != null) {
                Text("已发布，活动 ID ${result.id}")
                PrimaryButton("查看活动", onClick = {
                    navigate(::ScreenLotteryDetail, result.id, policy = CreatePolicy.New + ClearPolicy.Pop)
                })
                return@Column
            }
            val enabled = !submitting
            Input(state = eventTitle, hint = "活动标题", enabled = enabled, modifier = Modifier.fillMaxWidth())
            Input(state = description, hint = "活动说明，可填写领取方式", enabled = enabled, modifier = Modifier.fillMaxWidth())
            Text("报名截止时间（本地时间）")
            Input(state = deadline, hint = "YYYY-MM-DD HH:mm:ss", enabled = enabled, modifier = Modifier.fillMaxWidth())
            Input(state = minLevel, hint = "最低等级", enabled = enabled, modifier = Modifier.fillMaxWidth())
            Input(state = minCoin, hint = "最低银币", enabled = enabled, modifier = Modifier.fillMaxWidth())
            for ((index, prize) in prizes.withIndex()) {
                Input(state = prize.name, hint = "奖品 ${index + 1} 名称", enabled = enabled, modifier = Modifier.fillMaxWidth())
                Input(state = prize.count, hint = "数量", enabled = enabled, modifier = Modifier.fillMaxWidth())
                if (prizes.size > 1) {
                    SecondaryTextButton("移除奖品 ${index + 1}", enabled = enabled, onClick = { prizes.remove(prize) })
                }
            }
            if (prizes.size < LotteryRules.MAX_PRIZES) {
                SecondaryTextButton("添加奖品", enabled = enabled, onClick = { prizes += PrizeInput() })
            }
            PrimaryButton(if (submitting) "处理中…" else "发布抽奖", enabled = enabled, onClick = ::publish)
        }
    }
}
