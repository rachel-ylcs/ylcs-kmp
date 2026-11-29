package love.yinlin.data.douyin

import androidx.compose.runtime.Stable
import kotlinx.serialization.Serializable

@Stable
@Serializable
data class DouyinUser(
    val user: DouyinUserInfo, // 用户信息
    val background: String, // 背景图
    val location: String, // 定位
    val signature: String, // 个性签名
    val douyinNum: String, // 作品数
    val followNum: String, // 关注数
    val fansNum: String, // 粉丝数
    val likeNum: String, // 点赞数
)
