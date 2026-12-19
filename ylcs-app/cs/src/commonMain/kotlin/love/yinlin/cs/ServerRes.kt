package love.yinlin.cs

object ServerRes : APIRes("public") {
    object Activity : APIRes(this) {
        fun activity(uniqueId: String) = APIRes(this, "${uniqueId}.webp")
    }

    object Photo : APIRes(this) {
        fun pic(classification: String, index: Int, thumb: Boolean) = APIRes(
            parent = APIRes(this, classification),
            name = "$index${if (thumb) ".thumb" else ""}.webp"
        )
    }

    object Mod : APIRes(this) {
        class Song(sid: String) : APIRes(this, sid) {
            fun res(filename: String) = APIRes(this, filename)
        }
    }

    object Users : APIRes(this) {
        class User(uid: Int) : APIRes(this, "$uid") {
            val avatar = APIRes(this, "avatar.webp")
            val wall = APIRes(this, "wall.webp")

            inner class Pics : APIRes(this) {
                fun pic(uniqueId: String) = APIRes(this, "${uniqueId}.webp")
            }
        }
    }
}
