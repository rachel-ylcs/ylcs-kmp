package love.yinlin.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import love.yinlin.common.BilibiliManager
import love.yinlin.common.MessageType
import love.yinlin.compose.Device
import love.yinlin.compose.LocalImmersivePadding
import love.yinlin.compose.Theme
import love.yinlin.compose.ds.DataSourceInformation
import love.yinlin.compose.extension.movableComposable
import love.yinlin.compose.rememberDeviceType
import love.yinlin.compose.screen.Screen
import love.yinlin.compose.ui.container.Surface
import love.yinlin.compose.ui.input.PrimaryTextButton
import love.yinlin.compose.ui.layout.Pagination
import love.yinlin.compose.ui.layout.PaginationColumn
import love.yinlin.data.bilibili.Bilibili
import love.yinlin.data.bilibili.BilibiliComment
import love.yinlin.data.bilibili.BilibiliSubComment
import love.yinlin.tpl.bilibili.BilibiliAPI

@Stable
class ScreenBilibiliDetails(private val bilibili: Bilibili) : Screen() {
    private val pageComments = object : Pagination<BilibiliComment, String, Int>(
        default = 0,
        pageNum = BilibiliAPI.PAGE_SIZE
    ) {
        var cursor: Int = default
        override fun distinctValue(item: BilibiliComment): String = item.id
        override fun offset(item: BilibiliComment): Int = cursor
    }

    // 楼中楼默认只有少量预览，展开后替换为完整列表
    private val expandedReplies = mutableStateMapOf<String, List<BilibiliSubComment>>()
    private val loadingReplies = mutableStateMapOf<String, Boolean>()

    init {
        land(DataSourceInformation.CommonDownloadDialog)
    }

    override val title: String = "哔哩哔哩详情"

    override fun initialize() {
        launch { requestNewComments() }
    }

    private suspend fun requestNewComments() {
        val cookie = BilibiliManager.fetchBilibiliCookie() ?: return
        val [items, next] = BilibiliAPI.requestComments(bilibili.target, cookie, pageComments.default) ?: return
        pageComments.cursor = next ?: pageComments.default
        pageComments.newData(items)
        pageComments.canLoading = next != null
    }

    private suspend fun requestMoreComments() {
        val cookie = BilibiliManager.fetchBilibiliCookie() ?: return
        val next = pageComments.offset
        val [items, cursor] = BilibiliAPI.requestComments(bilibili.target, cookie, next) ?: return
        pageComments.cursor = cursor ?: pageComments.default
        pageComments.moreData(items)
        pageComments.canLoading = cursor != null
    }

    private fun requestReplies(comment: BilibiliComment) {
        if (loadingReplies[comment.id] == true) return
        loadingReplies[comment.id] = true
        launch {
            val cookie = BilibiliManager.fetchBilibiliCookie()
            val replies = if (cookie == null) null else BilibiliAPI.requestCommentReplies(bilibili.target, comment.id, cookie)
            if (replies != null) expandedReplies[comment.id] = replies
            loadingReplies.remove(comment.id)
        }
    }

    @Composable
    private fun ReplyLayout(manager: BilibiliManager, replies: List<BilibiliSubComment>) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(start = Theme.size.image9),
            tonalLevel = 5
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(Theme.padding.value),
                verticalArrangement = Arrangement.spacedBy(Theme.padding.v)
            ) {
                for (reply in replies) {
                    key(reply.id) {
                        with(manager) {
                            MessageUserLayout(modifier = Modifier.fillMaxWidth(), message = reply)
                            MessageTextRender(modifier = Modifier.fillMaxWidth(), text = reply.content, style = Theme.typography.v7)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun BilibiliCommentCard(manager: BilibiliManager, modifier: Modifier, comment: BilibiliComment) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(Theme.padding.v9)
        ) {
            with(manager) {
                MessageUserLayout(modifier = Modifier.fillMaxWidth(), message = comment)
                MessageTextRender(modifier = Modifier.fillMaxWidth(), text = comment.content, style = Theme.typography.v7)
                MessageMediaLayout(modifier = Modifier.fillMaxWidth(), medias = comment.medias)
            }

            val replies = expandedReplies[comment.id] ?: comment.subComments
            if (replies.isNotEmpty()) ReplyLayout(manager = manager, replies = replies)

            val total = comment.data.commentNum
            if (expandedReplies[comment.id] == null && total > comment.subComments.size) {
                PrimaryTextButton(
                    text = if (loadingReplies[comment.id] == true) "加载中..." else "查看全部 $total 条回复",
                    enabled = loadingReplies[comment.id] != true,
                    onClick = { requestReplies(comment) }
                )
            }
        }
    }

    private val bilibiliInfoLayout = movableComposable { manager: BilibiliManager, outerModifier: Modifier, innerModifier: Modifier ->
        Surface(
            modifier = outerModifier,
            contentAlignment = Alignment.TopCenter,
            contentPadding = Theme.padding.eValue,
            shadowElevation = Theme.shadow.v3,
        ) {
            Column(
                modifier = innerModifier,
                verticalArrangement = Arrangement.spacedBy(Theme.padding.v9)
            ) {
                with(manager) {
                    MessageLayout(modifier = Modifier.fillMaxWidth(), message = bilibili)
                }
            }
        }
    }

    @Composable
    private fun Portrait(manager: BilibiliManager) {
        PaginationColumn(
            items = pageComments.items,
            modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize(),
            key = { it.id },
            canRefresh = false,
            canLoading = pageComments.canLoading,
            onLoading = ::requestMoreComments,
            verticalArrangement = Arrangement.spacedBy(Theme.padding.v9),
            header = {
                bilibiliInfoLayout(manager, Modifier.fillMaxWidth(), Modifier.fillMaxWidth())
            }
        ) { comment ->
            BilibiliCommentCard(
                manager = manager,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Theme.padding.e),
                comment = comment
            )
        }
    }

    @Composable
    private fun Landscape(manager: BilibiliManager) {
        Row(modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize()) {
            bilibiliInfoLayout(
                manager,
                Modifier.width(Theme.size.cell1 * 1.25f).fillMaxHeight(),
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            )
            PaginationColumn(
                items = pageComments.items,
                modifier = Modifier.weight(1f).fillMaxHeight().padding(Theme.padding.e),
                key = { it.id },
                canRefresh = false,
                canLoading = pageComments.canLoading,
                onLoading = ::requestMoreComments,
                verticalArrangement = Arrangement.spacedBy(Theme.padding.v9)
            ) { comment ->
                BilibiliCommentCard(manager = manager, modifier = Modifier.fillMaxWidth(), comment = comment)
            }
        }
    }

    @Composable
    override fun Content() {
        val deviceType by rememberDeviceType()
        val manager: BilibiliManager = DataSourceInformation.manager(MessageType.Bilibili)
        when (deviceType) {
            Device.Type.PORTRAIT -> Portrait(manager = manager)
            Device.Type.LANDSCAPE, Device.Type.SQUARE -> Landscape(manager = manager)
        }
    }
}
