package love.yinlin.tpl.douyin

import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import love.yinlin.data.douyin.DouyinParameters
import love.yinlin.foundation.http.NetCookie
import love.yinlin.foundation.http.NetHeader

data class DouyinCookie(
    val ttwid: String,
    val fp: String,
    val msToken: String,
    val uifid: String,
    val acNonce: String = "",
    val acSignature: String = "",
    var webid: String = "",
) {
    val asCookies: NetCookie = NetCookie([
        Cookie("ttwid", ttwid, encoding = CookieEncoding.RAW),
        Cookie("s_v_web_id", fp, encoding = CookieEncoding.RAW),
        Cookie("msToken", msToken, encoding = CookieEncoding.RAW),
        Cookie("UIFID_TEMP", uifid, encoding = CookieEncoding.RAW),
        Cookie("UIFID", uifid, encoding = CookieEncoding.RAW),
        Cookie("__ac_nonce", acNonce, encoding = CookieEncoding.RAW),
        Cookie("__ac_signature", acSignature, encoding = CookieEncoding.RAW),
    ])

    val asParameters: DouyinParameters = DouyinParameters([
        "verifyFp" to fp,
        "fp" to fp,
        "msToken" to msToken
    ])

    companion object {
        internal fun captureWebID(headers: NetHeader): String? = headers["Cookie_ttwidinfo_webid"]?.takeIf { it.isNotBlank() }
    }
}
