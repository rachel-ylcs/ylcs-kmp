package love.yinlin.tpl.bilibili

import androidx.compose.runtime.Stable
import love.yinlin.foundation.http.NetCookie

@Stable
data class BilibiliCookie(
    val buvid3: String,
    val buvid4: String,
    val bnut: String,
) {
    val asCookies: NetCookie = NetCookie(
        "buvid3" to buvid3,
        "buvid4" to buvid4,
        "b_nut" to bnut,
    )
}
