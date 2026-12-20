package love.yinlin.tpl.redbook

import androidx.compose.runtime.Stable
import io.ktor.http.HttpHeaders
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import love.yinlin.data.redbook.*
import love.yinlin.exception.catching
import love.yinlin.foundation.NetClient
import love.yinlin.foundation.http.NetHeader
import love.yinlin.serialization.Array
import love.yinlin.serialization.Long
import love.yinlin.serialization.Object
import love.yinlin.serialization.String
import love.yinlin.serialization.parseJson
import love.yinlin.time.toLocalDateTime

@Stable
object RedBookAPI {
    @Stable
    object Fetcher {
        internal fun extractHtmlByPath(src: String, vararg path: String): String? {
            fun findValueRange(src: String, key: String): IntRange? {
                val escaped = Regex.escape(key)
                val header = Regex("""(?<![A-Za-z0-9_$])(?:"$escaped"|'$escaped'|$escaped)\s*:""")
                val m = header.find(src) ?: return null

                var i = m.range.last + 1
                while (i < src.length && src[i].isWhitespace()) i++
                if (i >= src.length) return null

                val start = i
                val first = src[i]

                if (first != '{' && first != '[') {
                    var j = i
                    while (j < src.length && src[j] !in ",}]") j++
                    return start ..< j
                }

                val close = if (first == '{') '}' else ']'
                var depth = 0
                var inStr: Char? = null
                var esc = false
                while (i < src.length) {
                    val ch = src[i]
                    if (inStr != null) {
                        when {
                            esc -> esc = false
                            ch == '\\' -> esc = true
                            ch == inStr -> inStr = null
                        }
                    } else {
                        when (ch) {
                            '"', '\'', '`' -> inStr = ch
                            first -> depth++
                            close -> if (--depth == 0) return start .. i
                        }
                    }
                    i++
                }
                return null
            }

            var scope = src
            for (key in path) {
                val range = findValueRange(scope, key) ?: return null
                scope = scope.substring(range.first, range.last + 1)
            }
            return scope
        }

        fun extractRedBook(note: JsonObject): RedBook {
            val noteCard = note["noteCard"].Object
            val user = noteCard["user"].Object
            val interactInfo = noteCard["interactInfo"].Object
            val cover = noteCard["cover"].Object
            val defaultUrl = cover["urlDefault"].String
            val picture = RedBookMedia.Image(image = defaultUrl)

            return RedBook(
                id = note["index"].String,
                user = RedBookUserInfo(
                    id = user["userId"].String,
                    name = user["nickName"].String,
                    avatar = user["avatar"].String
                ),
                time = noteCard["time"].Long.toLocalDateTime!!,
                title = noteCard["displayTitle"].String,
                data = RedBookData(
                    likeNum = interactInfo["likedCount"].String.filter { it.isDigit() }.toInt()
                ),
                medias = [picture],
                xsecToken = note["xsecToken"].String
            )
        }
    }

    suspend fun requestUserProfile(id: String): List<RedBook>? = NetClient.Common.request({
        url = RedBookUrl.userProfile(id)
        headers = [
            HttpHeaders.UserAgent to NetHeader.UserAgentDesktop,
            HttpHeaders.AcceptEncoding to NetHeader.AcceptEncodingDefault
        ]
    }) { html: String ->
        val json = html.substringAfterLast("window.__INITIAL_STATE__=").substringBeforeLast("</script>")
        val notes = Fetcher.extractHtmlByPath(json, "user", "notes").parseJson.Array
        buildList {
            for (note in notes) {
                if (note is JsonArray && note.isNotEmpty()) {
                    for (subNote in note) {
                        catching {
                            add(Fetcher.extractRedBook(subNote.Object))
                        }
                    }
                }
            }
        }
    }
}
