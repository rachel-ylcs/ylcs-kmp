package love.yinlin.cs

import love.yinlin.cs.APIConfig.coercePageNum
import love.yinlin.data.rachel.photo.PhotoAlbumList

fun ServerScope.photoAPI() {
    ApiPhotoSearchPhotoAlbums.response { keyword, ts, aid, num ->
        val photos: PhotoAlbumList = if (keyword == null) mysql.query("""
            SELECT aid, name, title, ts, location, author, keyword, picNum
            FROM photo
            WHERE picNum > 0 AND (ts < ? OR (ts = ? AND aid < ?))
            ORDER BY ts DESC, aid DESC
            LIMIT ?
        """, [ts, ts, aid, num.coercePageNum]) else mysql.query("""
            SELECT aid, name, title, ts, location, author, keyword, picNum
            FROM photo
            WHERE picNum > 0 AND (ts < ? OR (ts = ? AND aid < ?)) AND (JSON_CONTAINS(keyword, JSON_QUOTE(?)) OR location = ? OR author = ? OR title LIKE CONCAT('%', ?, '%'))
            ORDER BY ts DESC, aid DESC
            LIMIT ?
        """, [ts, ts, aid, keyword, keyword, keyword, keyword, num.coercePageNum])
        result(photos)
    }
}
