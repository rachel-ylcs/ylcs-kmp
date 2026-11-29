package love.yinlin.tpl.douyin

import androidx.compose.runtime.Stable

@Stable
object DouyinUrl {
    const val BASE_URL = "https://www.douyin.com"
    const val AWEME_URL = "$BASE_URL/aweme/v1/web"
    const val POST_URL = "$AWEME_URL/aweme/post/"
    const val COMMENT_URL = "$AWEME_URL/comment/list/"
    const val REPLY_URL = "$AWEME_URL/comment/list/reply/"
    const val PROFILE_URL = "$AWEME_URL/user/profile/other/"

    fun userUrl(secUid: String) = "${BASE_URL}/user/$secUid"
    fun videoUrl(awemeId: String) = "${BASE_URL}/video/$awemeId"
}
