package love.yinlin.common

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.vector.ImageVector
import love.yinlin.compose.screen.BasicScreen
import love.yinlin.compose.ui.icon.Icons
import love.yinlin.compose.ui.icon.Icons2
import love.yinlin.data.information.DataValue
import love.yinlin.data.information.UnifiedData
import love.yinlin.data.information.UnifiedMessage
import love.yinlin.data.redbook.RedBook
import love.yinlin.data.redbook.RedBookData
import love.yinlin.data.redbook.RedBookUserInfo
import love.yinlin.screen.ScreenRedBookSettings
import love.yinlin.tpl.redbook.RedBookAPI

@Stable
object RedBookManager : MessageManager<RedBook>() {
    override val name: String = "小红书"
    override val icon: ImageVector = Icons2.RedBook
    override val level: APILevel = APILevel.ALPHA

    override suspend fun onNewData(flushContent: () -> Unit): Boolean {
        val rachel = RedBookUserInfo.Default[0].id
        val result = RedBookAPI.requestUserProfile(rachel)
        items = result?.sortedDescending() ?: []

        return false
    }

    override suspend fun onMoreData(): Boolean = false

    override fun BasicScreen.openSettings() = navigate(::ScreenRedBookSettings)

    override fun convertDataValueList(data: UnifiedData): List<DataValue> = if (data is RedBookData) [
        DataValue(title = "点赞", value = data.likeNum.toString(), icon = Icons.ThumbUp),
    ] else []

    override fun checkExtraData(message: UnifiedMessage): Boolean = false
}
