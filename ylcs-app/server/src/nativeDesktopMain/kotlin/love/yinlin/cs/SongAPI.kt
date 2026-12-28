package love.yinlin.cs

import love.yinlin.cs.APIConfig.MAX_SONG_COMMENT_LENGTH
import love.yinlin.cs.APIConfig.coercePageNum
import love.yinlin.cs.mysql.values
import love.yinlin.data.rachel.profile.UserPrivilege
import love.yinlin.data.rachel.song.Song
import love.yinlin.data.rachel.song.SongComment
import love.yinlin.serialization.to

fun ServerScope.songAPI() {
    ApiSongGetSongLibrary.response {
        val songs = mysql.query<Song>("SELECT sid, version, name, time, singer, lyricist, composer, album, animation, video, rhyme, accompaniment FROM song")
        result(songs)
    }

    ApiSongGetSong.response { sid ->
        val song = mysql.queryOneNull<Song>("""
            SELECT sid, version, name, time, singer, lyricist, composer, album, animation, video, rhyme, accompaniment
			FROM song
            WHERE sid = ?
        """, [sid])
        if (song == null) failure("此歌曲未收录") else result(song)
    }

    ApiSongGetSongComments.response { sid, cid, num ->
        val songComment = mysql.query<SongComment>("""
            SELECT cid, user.uid, ts, content, name, label, exp
            FROM song_comment
            LEFT JOIN user
            ON song_comment.uid = user.uid
            WHERE sid = ? AND isDeleted = 0 AND cid > ?
            ORDER BY cid
            LIMIT ?
        """, [sid, cid, num.coercePageNum])
        result(songComment)
    }

    ApiSongSendSongComment.response { token, sid, content ->
        if (content.length > MAX_SONG_COMMENT_LENGTH) failure("评论内容过长")
        checker {
            NotEmpty check content
        }

        val uid = AN.throwExpireToken(token)
        val cid = mysql.insertGenerated("""
            INSERT INTO song_comment(sid, uid, content) ${values(3)}
        """, [sid, uid, content]).toLong()
        result(cid)
    }

    ApiSongDeleteSongComment.response { token, cid ->
        checker {
            ID check cid
        }

        val uid = AN.throwExpireToken(token)
        mysql.transaction { transaction ->
            val isModerator = transaction.queryJson("""
                SELECT 1 FROM user WHERE uid = ? AND (privilege & ${UserPrivilege.VIP_TOPIC}) != 0 FOR SHARE
            """, [uid]).isNotEmpty()
            if (!isModerator && transaction.queryJson("""
                SELECT 1 FROM song_comment WHERE cid = ? AND uid = ? AND isDeleted = 0 FOR UPDATE
            """, [cid, uid]).isEmpty()) failure("无权限")
            transaction.executeAffect("UPDATE song_comment SET isDeleted = 1 WHERE cid = ?", [cid])
        }
    }
}
