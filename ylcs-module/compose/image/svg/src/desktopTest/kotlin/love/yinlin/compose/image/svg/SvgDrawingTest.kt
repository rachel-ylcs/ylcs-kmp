package love.yinlin.compose.image.svg

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import love.yinlin.foundation.parser.svg.Svg as SvgParser
import love.yinlin.compose.ui.image.Image
import org.jetbrains.skia.Bitmap
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SvgDrawingTest {
    @BeforeTest
    @OptIn(InternalComposeUiApi::class)
    fun initializeGraphics() = registerSkikoComposeImplementation()

    @Test
    @OptIn(ExperimentalComposeUiApi::class)
    fun rendersBothSynchronousImageOverloadsInAComposeScene() {
        val text = "<svg width='20' height='20'><rect width='20' height='20' fill='red'/></svg>"
        val document = SvgParser.parse(text)
        val scene = ImageComposeScene(20, 20)
        try {
            scene.setContent { Image(svg = document) }
            scene.render().use { image -> Bitmap.makeFromImage(image).use { assertEquals(0xFFFF0000.toInt(), it.getColor(10, 10)) } }
            scene.setContent { Image(svg = text) }
            scene.render().use { image -> Bitmap.makeFromImage(image).use { assertEquals(0xFFFF0000.toInt(), it.getColor(10, 10)) } }
        }
        finally {
            scene.close()
        }
    }

    @Test
    fun drawsParsedPathsWithViewportStyleClipAndLocalUse() {
        val pixels = draw("""
            <svg width="40" height="20" viewBox="10 20 20 20">
                <defs>
                    <path id="square" d="M0 0h16v16H0z"/>
                    <clipPath id="left"><rect x="0" y="0" width="8" height="16"/></clipPath>
                </defs>
                <g transform="translate(12 22)" color="rebeccapurple" fill="currentColor" clip-path="url(#left)">
                    <use href="#square"/>
                </g>
            </svg>
        """.trimIndent())
        assertEquals(Color.Transparent, pixels[2, 8])
        assertEquals(Color(0xFF663399), pixels[15, 8])
        assertEquals(Color.Transparent, pixels[25, 8])
    }

    @Test
    fun compositesGroupOpacityOnceAndDrawsLinearGradients() {
        val pixels = draw("""
            <svg width="40" height="20" viewBox="0 0 40 20">
                <defs><linearGradient id="colors"><stop stop-color="red"/><stop offset="1" stop-color="blue"/></linearGradient></defs>
                <rect width="40" height="10" fill="url(#colors)"/>
                <g opacity=".5" fill="#0f0">
                    <rect y="10" width="22" height="10"/>
                    <rect x="12" y="10" width="22" height="10"/>
                </g>
            </svg>
        """.trimIndent())
        assertTrue(pixels[3, 5].red > pixels[3, 5].blue)
        assertTrue(pixels[36, 5].blue > pixels[36, 5].red)
        assertTrue(pixels[4, 15].alpha in 0.49f .. 0.51f)
        assertEquals(pixels[4, 15], pixels[16, 15])
    }

    @Test
    fun drawsTextAtItsParsedBaseline() {
        val measurer = TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr)
        val pixels = draw("<svg width='40' height='20'><text x='2' y='13' fill='blue' font-size='12'>SVG</text></svg>", measurer)
        assertTrue((0 ..< 13).any { y -> (2 ..< 34).any { x -> pixels[x, y].alpha > 0f && pixels[x, y].blue > 0.9f } })
        assertEquals(Color.Transparent, pixels[4, 19])
    }

    private fun draw(text: String, measurer: TextMeasurer? = null): androidx.compose.ui.graphics.PixelMap {
        val bitmap = ImageBitmap(40, 20)
        val painter = SvgPainter(SvgDrawing(SvgParser.parse(text)).build(text.length), measurer)
        val size = Size(40f, 20f)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), size) {
            with(painter) { draw(size) }
        }
        return bitmap.toPixelMap()
    }
}
