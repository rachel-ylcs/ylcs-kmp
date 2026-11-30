package love.yinlin.tpl.bilibili

import androidx.compose.runtime.Stable
import love.yinlin.foundation.http.NetCookie

/**
 * 游客身份
 *
 * @param buvid3 设备ID（`/x/frontend/finger/spi` 下发）
 * @param buvid4 设备指纹（与 buvid3 成对下发，服务端会校验两者一致性）
 * @param bnut 首次访问首页下发的时间戳，用于配合 buvid 通过风控
 */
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
