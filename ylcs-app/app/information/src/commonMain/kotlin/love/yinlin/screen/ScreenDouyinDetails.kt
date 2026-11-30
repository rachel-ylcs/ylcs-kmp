package love.yinlin.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import love.yinlin.common.DouyinManager
import love.yinlin.common.MessageType
import love.yinlin.compose.Device
import love.yinlin.compose.LocalImmersivePadding
import love.yinlin.compose.Theme
import love.yinlin.compose.ds.DataSourceInformation
import love.yinlin.compose.extension.movableComposable
import love.yinlin.compose.rememberDeviceType
import love.yinlin.compose.screen.Screen
import love.yinlin.compose.ui.container.Surface
import love.yinlin.compose.ui.layout.Pagination
import love.yinlin.compose.ui.layout.PaginationColumn
import love.yinlin.data.douyin.Douyin
import love.yinlin.data.douyin.DouyinComment
import love.yinlin.tpl.douyin.DouyinAPI

@Stable
class ScreenDouyinDetails(private val douyin: Douyin) : Screen() {
    private val pageComments = object : Pagination<DouyinComment, String, Int>(
        default = 0,
        pageNum = DouyinAPI.COMMENT_PAGE_SIZE
    ) {
        var cursor: Int = default
        override fun distinctValue(item: DouyinComment): String = item.id
        override fun offset(item: DouyinComment): Int = cursor
    }

    init {
        land(DataSourceInformation.CommonDownloadDialog)
        land(DataSourceInformation.ChoiceDialog)
    }

    override val title: String = "抖音详情"

    override fun initialize() {
        launch { requestNewComments() }
    }

    private suspend fun requestNewComments() {
        val cookie = DouyinManager.fetchDouyinCookie() ?: return
        (val cursor, val hasMore, val items) = DouyinAPI.requestComments(douyin.id, cookie, pageComments.default) ?: return
        pageComments.cursor = cursor
        pageComments.newData(items)
        pageComments.canLoading = hasMore
    }

    private suspend fun requestMoreComments() {
        val cookie = DouyinManager.fetchDouyinCookie() ?: return
        (val cursor, val hasMore, val items) = DouyinAPI.requestComments(douyin.id, cookie, pageComments.offset) ?: return
        pageComments.cursor = cursor
        pageComments.moreData(items)
        pageComments.canLoading = hasMore
    }

    @Composable
    private fun DouyinCommentCard(manager: DouyinManager, modifier: Modifier, comment: DouyinComment) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(Theme.padding.v9),
        ) {
            with(manager) {
                MessageUserLayout(modifier = Modifier.fillMaxWidth(), message = comment)
                MessageTextRender(modifier = Modifier.fillMaxWidth(), text = comment.content, style = Theme.typography.v7)
                MessageMediaFlow(modifier = Modifier.fillMaxWidth(), medias = comment.medias)
            }
        }
    }

    private val douyinInfoLayout = movableComposable { manager: DouyinManager, outerModifier: Modifier, innerModifier: Modifier ->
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
                    InnerMessageLayout(modifier = Modifier.fillMaxWidth(), message = douyin)
                }
            }
        }
    }

    @Composable
    private fun Portrait(manager: DouyinManager) {
        PaginationColumn(
            items = pageComments.items,
            modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize(),
            key = { it.id },
            canRefresh = true,
            canLoading = pageComments.canLoading,
            onRefresh = ::requestNewComments,
            onLoading = ::requestMoreComments,
            verticalArrangement = Arrangement.spacedBy(Theme.padding.v9),
            header = {
                douyinInfoLayout(manager, Modifier.fillMaxWidth(), Modifier.fillMaxWidth())
            }
        ) {
            DouyinCommentCard(manager = manager, modifier = Modifier.fillMaxWidth().padding(horizontal = Theme.padding.e), comment = it)
        }
    }

    @Composable
    private fun Landscape(manager: DouyinManager) {
        Row(modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize()) {
            douyinInfoLayout(manager, Modifier.width(Theme.size.cell1 * 1.25f).fillMaxHeight(), Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
            PaginationColumn(
                items = pageComments.items,
                modifier = Modifier.weight(1f).fillMaxHeight().padding(Theme.padding.e),
                key = { it.id },
                canRefresh = true,
                canLoading = pageComments.canLoading,
                onRefresh = ::requestNewComments,
                onLoading = ::requestMoreComments,
                verticalArrangement = Arrangement.spacedBy(Theme.padding.v9)
            ) {
                DouyinCommentCard(manager = manager, modifier = Modifier.fillMaxWidth(), comment = it)
            }
        }
    }

    @Composable
    override fun Content() {
        val deviceType by rememberDeviceType()
        val manager: DouyinManager = DataSourceInformation.manager(MessageType.Douyin)
        when (deviceType) {
            Device.Type.PORTRAIT -> Portrait(manager = manager)
            Device.Type.LANDSCAPE, Device.Type.SQUARE -> Landscape(manager = manager)
        }
    }
}
