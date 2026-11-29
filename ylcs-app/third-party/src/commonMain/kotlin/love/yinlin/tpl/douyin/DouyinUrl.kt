package love.yinlin.tpl.douyin

import androidx.compose.runtime.Stable

@Stable
object DouyinUrl {
    const val BASE_URL = "https://www.douyin.com"
    const val POST_URL = "$BASE_URL/aweme/v1/web/aweme/post/"

    fun userUrl(secUid: String) = "${BASE_URL}/user/$secUid"
}
