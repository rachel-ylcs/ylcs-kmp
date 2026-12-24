package love.yinlin.compose.image.data

import androidx.compose.runtime.Stable

@Stable
class ImageInputData private constructor(val bytes: ByteArray, val origin: ImageOrigin, internal val livePhotoVideo: ByteArray?) {
    constructor(bytes: ByteArray, origin: ImageOrigin = ImageOrigin.Local) : this(bytes, origin, null)

    /** 自定义输入可以直接返回已配对的封面和视频。 */
    constructor(photo: ByteArray, video: ByteArray, origin: ImageOrigin = ImageOrigin.Local) : this(photo, origin, video)
}
