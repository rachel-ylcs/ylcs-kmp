package love.yinlin.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import love.yinlin.common.DouyinManager
import love.yinlin.common.MessageType
import love.yinlin.compose.Device
import love.yinlin.compose.LocalImmersivePadding
import love.yinlin.compose.Theme
import love.yinlin.compose.ds.DataSourceInformation
import love.yinlin.compose.extension.movableComposable
import love.yinlin.compose.extension.mutableRefStateOf
import love.yinlin.compose.rememberDeviceType
import love.yinlin.compose.screen.Screen
import love.yinlin.compose.ui.animation.CircleLoading
import love.yinlin.compose.ui.container.Surface
import love.yinlin.compose.ui.container.itemKey
import love.yinlin.data.douyin.Douyin
import love.yinlin.data.douyin.DouyinComment
import love.yinlin.extension.then
import love.yinlin.tpl.douyin.DouyinAPI

@Stable
class ScreenDouyinDetails(private val douyin: Douyin) : Screen() {
    private var comments: List<DouyinComment>? by mutableRefStateOf(null)

    init {
        land(DataSourceInformation.CommonDownloadDialog)
    }

    override val title: String = "抖音详情"

    override fun initialize() {
        launch {
            comments = run {
                val cookie = DouyinManager.fetchDouyinCookie()
                if (cookie != null) DouyinAPI.requestDouyinComments(douyin.id, cookie) else null
            }
        }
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
                MessageMediaLayout(modifier = Modifier.fillMaxWidth(), medias = comment.medias)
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
                    MessageLayout(modifier = Modifier.fillMaxWidth(), message = douyin)
                }
            }
        }
    }

    @Composable
    private fun Portrait(manager: DouyinManager) {
        LazyColumn(
            modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(Theme.padding.v9)
        ) {
            itemKey("WeiboLayout") {
                douyinInfoLayout(manager, Modifier.fillMaxWidth(), Modifier.fillMaxWidth())
            }
            comments?.then { douyinComments ->
                items(items = douyinComments, key = { it.id }) {
                    DouyinCommentCard(manager = manager, modifier = Modifier.fillMaxWidth().padding(horizontal = Theme.padding.e), comment = it)
                }
            }
        }
    }

    @Composable
    private fun Landscape(manager: DouyinManager) {
        Row(modifier = Modifier.padding(LocalImmersivePadding.current).fillMaxSize()) {
            douyinInfoLayout(manager, Modifier.width(Theme.size.cell1 * 1.25f).fillMaxHeight(), Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight().padding(Theme.padding.e),
                contentAlignment = Alignment.Center
            ) {
                val douyinComments = comments
                if (douyinComments == null) CircleLoading.Content()
                else if (douyinComments.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(Theme.padding.v9)
                    ) {
                        items(items = douyinComments, key = { it.id }) {
                            DouyinCommentCard(manager = manager, modifier = Modifier.fillMaxWidth(), comment = it)
                        }
                    }
                }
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
