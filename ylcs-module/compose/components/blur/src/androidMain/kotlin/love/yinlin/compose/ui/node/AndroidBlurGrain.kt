package love.yinlin.compose.ui.node

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Shader
import java.lang.ref.WeakReference
import kotlin.random.Random

internal class AndroidBlurGrain : BlurGrain {
    private var repeating: BitmapShader? = null
    private var scaleOfShader = 0f

    override fun shader(scale: Float): BitmapShader {
        val cached = repeating
        if (cached != null && scaleOfShader == scale) return cached

        val shader = BitmapShader(grainTile(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)

        if (1f - scale >= 0.001f) {
            val unit = 1f / scale
            val mapping = Matrix()
            mapping.setScale(unit, unit)
            shader.setLocalMatrix(mapping)
        }

        scaleOfShader = scale
        repeating = shader
        return shader
    }

    override fun release() {
        repeating = null
    }

    private companion object {
        private const val TILE_SIZE = 64
        private var sharedTile = WeakReference<Bitmap>(null)

        @Synchronized
        fun grainTile(): Bitmap {
            sharedTile.get()?.let { return it }

            val random = Random(19221211)
            val pixels = IntArray(TILE_SIZE * TILE_SIZE) {
                val sample = random.nextInt()
                val gray = sample and 0xFF
                (sample and 0xFF000000.toInt()) or (gray * 0x010101)
            }
            val tile = Bitmap.createBitmap(pixels, TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
            sharedTile = WeakReference(tile)
            return tile
        }
    }
}
