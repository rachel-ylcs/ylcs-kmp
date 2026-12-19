package love.yinlin.cs

object ServerStaticRes : APIStaticRes() {
    object Assets : APIStaticRes(this) {
        val DefaultAvatar = APIStaticRes(this, "default_avatar.webp")
        val DefaultWall = APIStaticRes(this, "default_wall.webp")

        object Label : APIStaticRes(this) {
            fun pic(name: String) = APIStaticRes(this, "img_label_$name.webp")
        }
    }

    object Emoji : APIStaticRes(this) {
        fun webp(id: Int) = APIStaticRes(this, "${id}.webp")
        fun lottie(id: Int) = APIStaticRes(this, "${id}.json")
    }

    object Game : APIStaticRes(this) {
        fun res(id: Int, key: String = "") = APIStaticRes(this, "game$id$key.webp")
        object Rhyme : APIStaticRes(this) {
            object CV : APIStaticRes(this) {
                fun illustration(id: Int) = APIStaticRes(this, "cv$id.webp")
            }
            fun res(filename: String) = APIStaticRes(this, filename)
        }
    }
}
