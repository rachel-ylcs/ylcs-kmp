package love.yinlin.compose.ui.container

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class PaletteQuantizerTest {
    @Test
    fun mergingColorsHonorsTheSwatchLimitAndConservesPopulation() {
        val colors: IntArray = [Color.Red.toArgb(), Color.Green.toArgb(), Color.Blue.toArgb(), Color.Red.toArgb()]
        val swatches = ColorCutQuantizer(colors, maximumColorCount = 2, filters = []).quantize()

        assertEquals(2, swatches.size)
        assertEquals(colors.size, swatches.sumOf { it.population })
    }

    @Test
    fun filteringDarkPixelsRemovesTheirPopulationAndARefreshKeepsThePreviousPalette() {
        val red = Color.Red.toArgb()
        val pixels: IntArray = [red, Color.Black.toArgb(), red]
        val filter = Palette.Filter { _, hsl -> hsl[2] > 0.05f }
        val swatches = ColorCutQuantizer(pixels, maximumColorCount = 2, filters = [filter]).quantize()
        val palette = Palette(swatches, [])
        val state = PaletteState()
        state.publish(palette)

        assertEquals(2, palette.dominantSwatch?.population)
        state.beginGeneration()
        assertEquals(PaletteStatus.Refreshing, state.status)
        state.fail(IllegalStateException("refresh failed"))
        assertEquals(PaletteStatus.Error, state.status)
        assertSame(palette, state.palette)
    }
}
