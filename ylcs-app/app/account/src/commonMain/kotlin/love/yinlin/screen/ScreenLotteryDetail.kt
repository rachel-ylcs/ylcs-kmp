package love.yinlin.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import love.yinlin.app
import love.yinlin.compose.LocalImmersivePadding
import love.yinlin.compose.Theme
import love.yinlin.compose.bold
import love.yinlin.compose.extension.mutableRefStateOf
import love.yinlin.compose.screen.Screen
import love.yinlin.compose.ui.input.PrimaryButton
import love.yinlin.compose.ui.input.SecondaryOutlinedButton
import love.yinlin.compose.ui.input.SecondaryTextButton
import love.yinlin.compose.ui.text.Input
import love.yinlin.compose.ui.text.InputState
import love.yinlin.compose.ui.text.Text
import love.yinlin.cs.*
import love.yinlin.data.rachel.lottery.LotteryDetail
import love.yinlin.data.rachel.lottery.LotteryState
import love.yinlin.data.rachel.lottery.LotteryProof

@Stable
class ScreenLotteryDetail(private val id: Long) : Screen() {
    override val title: String = "抽奖详情"

    private var detail by mutableRefStateOf<LotteryDetail?>(null)
    private var loading by mutableRefStateOf(false)
    private var acting by mutableRefStateOf(false)
    private var deadlineReached by mutableRefStateOf(false)
    private var verification by mutableRefStateOf<String?>(null)
    private var verifying by mutableRefStateOf(false)
    private var observedCommitment: String? = null
    private val savedCommitment = InputState(maxLength = 64)

    private suspend fun refresh() {
        if (loading) return
        loading = true
        try {
            ApiLotteryDetail.request(id) {
                if (it.finalization == null && observedCommitment == null) observedCommitment = it.commitment
                if (detail?.copy(serverTime = it.serverTime) != it) verification = null
                detail = it
                deadlineReached = it.serverTime >= it.rules.deadline
            }.errorTip
        } finally {
            loading = false
        }
    }

    private fun join() {
        if (acting || loading) return
        val current = detail ?: return
        val profile = app.config.userProfile ?: return
        if (current.finalization != null || deadlineReached || profile.uid in current.participants) return
        if (profile.level < current.rules.minLevel || profile.coin < current.rules.minCoin) return
        acting = true
        launch {
            try {
                ApiLotteryJoin.request(app.config.userToken, id) { }.errorTip
                refresh()
            } finally {
                acting = false
            }
        }
    }

    private fun finalize(draw: Boolean) {
        if (acting || loading) return
        acting = true
        launch {
            try {
                val message = if (draw) "立即开奖并锁定当前报名名单？" else "取消本次抽奖并锁定当前报名名单？"
                if (slot.confirm.open(content = message)) {
                    val token = app.config.userToken
                    if (draw) ApiLotteryDraw.request(token, id) { }.errorTip
                    else ApiLotteryCancel.request(token, id) { }.errorTip
                    refresh()
                }
            } finally {
                acting = false
            }
        }
    }

    private fun verify(current: LotteryDetail) {
        if (verifying) return
        val previous = savedCommitment.text.trim().ifEmpty { observedCommitment.orEmpty() }
        verifying = true
        launch {
            try {
                val valid = withContext(Dispatchers.Default) { LotteryProof.verify(current, previous.ifEmpty { current.commitment }) }
                if (detail?.finalization == current.finalization) {
                    verification = when {
                        !valid -> "验算失败，承诺、名单或结果不一致"
                        previous.isEmpty() -> "当前公开数据验算通过，可输入此前保存的承诺进行核对"
                        else -> "验算通过，与此前的公开承诺一致"
                    }
                }
            } finally {
                verifying = false
            }
        }
    }

    @Composable
    private fun Actions(current: LotteryDetail) {
        val profile = app.config.userProfile
        val state = current.finalization?.state ?: LotteryState.OPEN
        val enabled = !acting && !loading
        val joined = profile != null && profile.uid in current.participants
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Theme.padding.h), verticalArrangement = Arrangement.spacedBy(Theme.padding.v)) {
            SecondaryTextButton("刷新", enabled = enabled, onClick = { launch { refresh() } })
            if (state == LotteryState.OPEN) {
                when {
                    joined -> Text("你已参加")
                    deadlineReached -> Unit
                    profile == null -> PrimaryButton("登录后参加", onClick = { navigate(::ScreenLogin) })
                    profile.level < current.rules.minLevel -> Text("等级不足")
                    profile.coin < current.rules.minCoin -> Text("银币不足")
                    else -> PrimaryButton("参加抽奖", enabled = enabled, onClick = ::join)
                }
                if (profile != null && profile.hasPrivilegeVIPAccount) {
                    PrimaryButton("开奖", enabled = enabled, onClick = { finalize(draw = true) })
                    SecondaryOutlinedButton("取消活动", enabled = enabled, onClick = { finalize(draw = false) })
                }
            }
        }
        if (state == LotteryState.DRAWN && joined) {
            val prize = current.finalization?.winners?.firstOrNull { it.uid == profile?.uid }
            Text(if (prize == null) "你未中奖" else "你获得了 ${current.rules.prizes.getOrNull(prize.prizeIndex)?.name.orEmpty()}")
        }
    }

    @Composable
    override fun Content() {
        LaunchedEffect(Unit) { refresh() }
        val current = detail
        LaunchedEffect(current) {
            if (current != null && current.finalization == null && !deadlineReached) {
                delay(current.rules.deadline - current.serverTime)
                deadlineReached = true
            }
        }
        LazyColumn(
            modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize(),
            contentPadding = Theme.padding.eValue,
            verticalArrangement = Arrangement.spacedBy(Theme.padding.v9),
        ) {
            if (current == null) {
                item {
                    if (loading) Text("正在获取抽奖详情…")
                    else SecondaryTextButton("加载失败，重试", onClick = { launch { refresh() } })
                }
                return@LazyColumn
            }
            val rules = current.rules
            val final = current.finalization
            item { Text(rules.title, style = Theme.typography.v4.bold) }
            item { Text(lotteryStatus(final?.state ?: LotteryState.OPEN, deadlineReached)) }
            if (rules.description.isNotBlank()) item { Text(rules.description) }
            item { Text("报名截止 ${lotteryDate(rules.deadline)}") }
            item { Text("参与条件 Lv.${rules.minLevel} · ${rules.minCoin} 银币（报名时不扣除）") }
            items(rules.prizes) { Text("${it.name} × ${it.count}") }
            item { Actions(current) }

            item { Text("参与名单（${current.participants.size} 人）", style = Theme.typography.v6.bold) }
            if (current.participants.isEmpty()) item { Text("暂无参与者") }
            items(current.participants.chunked(24)) { users ->
                SelectionContainer { Text(users.joinToString(" · ")) }
            }

            if (final != null) {
                item { Text("封存时间 ${lotteryDate(final.closedAt)}") }
                final.winners?.let { winners ->
                    item { Text("中奖名单（${winners.size} 人）", style = Theme.typography.v6.bold) }
                    if (winners.isEmpty()) item { Text("本场无人中奖") }
                    items(winners, key = { it.uid }) { winner ->
                        Text("UID ${winner.uid} · ${rules.prizes.getOrNull(winner.prizeIndex)?.name.orEmpty()}")
                    }
                }
            }

            item {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(Theme.padding.v)) {
                        Text("验算材料 · 版本 ${current.algorithm}", style = Theme.typography.v6.bold)
                        Text("公开承诺\n${current.commitment}")
                        Text("规则摘要\n${current.rulesHash}")
                        Text("公开种子\n${current.publicSeed}")
                        if (final != null) {
                            Text("揭示种子\n${final.privateSeed}")
                            Text("封存摘要\n${final.sealedHash}")
                        }
                    }
                }
            }
            if (final != null) {
                item {
                    Input(state = savedCommitment, hint = "此前保存的公开承诺（可选）", modifier = Modifier.fillMaxWidth())
                    SecondaryOutlinedButton("本地验算", enabled = !verifying, onClick = { verify(current) })
                    verification?.let { Text(it) }
                }
            }
        }
    }
}
