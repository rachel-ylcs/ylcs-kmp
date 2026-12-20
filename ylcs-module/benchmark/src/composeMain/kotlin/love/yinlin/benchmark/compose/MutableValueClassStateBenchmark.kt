package love.yinlin.benchmark.compose

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import kotlinx.benchmark.*
import love.yinlin.compose.graphics.HSV
import love.yinlin.compose.state.mutableBiasAlignmentStateOf
import love.yinlin.compose.state.mutableColorStateOf
import love.yinlin.compose.state.mutableDpOffsetStateOf
import love.yinlin.compose.state.mutableDpSizeStateOf
import love.yinlin.compose.state.mutableDpStateOf
import love.yinlin.compose.state.mutableEnumStateOf
import love.yinlin.compose.state.mutableHSVStateOf
import love.yinlin.compose.state.mutableIntOffsetStateOf
import love.yinlin.compose.state.mutableIntSizeStateOf
import love.yinlin.compose.state.mutableOffsetStateOf
import love.yinlin.compose.state.mutableSizeStateOf

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.NANOSECONDS)
open class MutableValueClassStateBenchmark {
    private enum class SampleMode { First, Second }

    private val firstEnum = SampleMode.First
    private val secondEnum = SampleMode.Second
    private val enumState = mutableEnumStateOf(firstEnum)
    private val genericEnumState = mutableStateOf(firstEnum)

    private val firstBiasAlignment = BiasAlignment(-0.25f, 0.5f)
    private val secondBiasAlignment = BiasAlignment(0.75f, -0.25f)
    private val biasAlignmentState = mutableBiasAlignmentStateOf(firstBiasAlignment)
    private val genericBiasAlignmentState = mutableStateOf(firstBiasAlignment)

    private val firstColor = Color.Red
    private val secondColor = Color.Blue
    private val colorState = mutableColorStateOf(firstColor)
    private val genericColorState = mutableStateOf(firstColor)

    private val firstHsv = HSV(40f, 0.7f, 0.8f)
    private val secondHsv = HSV(195f, 0.5f, 0.9f)
    private val hsvState = mutableHSVStateOf(firstHsv)
    private val genericHsvState = mutableStateOf(firstHsv)

    private val firstDp = 12.dp
    private val secondDp = 24.dp
    private val dpState = mutableDpStateOf(firstDp)
    private val genericDpState = mutableStateOf(firstDp)

    private val firstOffset = Offset(-3f, 8f)
    private val secondOffset = Offset(17f, -13f)
    private val offsetState = mutableOffsetStateOf(firstOffset)
    private val genericOffsetState = mutableStateOf(firstOffset)

    private val firstIntOffset = IntOffset(-3, 8)
    private val secondIntOffset = IntOffset(17, -13)
    private val intOffsetState = mutableIntOffsetStateOf(firstIntOffset)
    private val genericIntOffsetState = mutableStateOf(firstIntOffset)

    private val firstDpOffset = DpOffset((-3).dp, 8.dp)
    private val secondDpOffset = DpOffset(17.dp, (-13).dp)
    private val dpOffsetState = mutableDpOffsetStateOf(firstDpOffset)
    private val genericDpOffsetState = mutableStateOf(firstDpOffset)

    private val firstSize = Size(120f, 80f)
    private val secondSize = Size(240f, 160f)
    private val sizeState = mutableSizeStateOf(firstSize)
    private val genericSizeState = mutableStateOf(firstSize)

    private val firstIntSize = IntSize(120, 80)
    private val secondIntSize = IntSize(240, 160)
    private val intSizeState = mutableIntSizeStateOf(firstIntSize)
    private val genericIntSizeState = mutableStateOf(firstIntSize)

    private val firstDpSize = DpSize(120.dp, 80.dp)
    private val secondDpSize = DpSize(240.dp, 160.dp)
    private val dpSizeState = mutableDpSizeStateOf(firstDpSize)
    private val genericDpSizeState = mutableStateOf(firstDpSize)

    @Benchmark
    open fun updateEnum(): Int {
        enumState.value = if (enumState.value == firstEnum) secondEnum else firstEnum
        val value = enumState.value
        return value.ordinal
    }

    @Benchmark
    open fun updateGenericEnum(): Int {
        genericEnumState.value = if (genericEnumState.value == firstEnum) secondEnum else firstEnum
        val value = genericEnumState.value
        return value.ordinal
    }

    @Benchmark
    open fun updateBiasAlignment(): Float {
        biasAlignmentState.value = if (biasAlignmentState.value == firstBiasAlignment) secondBiasAlignment else firstBiasAlignment
        val value = biasAlignmentState.value
        return value.horizontalBias + value.verticalBias
    }

    @Benchmark
    open fun updateGenericBiasAlignment(): Float {
        genericBiasAlignmentState.value = if (genericBiasAlignmentState.value == firstBiasAlignment) secondBiasAlignment else firstBiasAlignment
        val value = genericBiasAlignmentState.value
        return value.horizontalBias + value.verticalBias
    }

    @Benchmark
    open fun updateColor(): Long {
        colorState.value = if (colorState.value == firstColor) secondColor else firstColor
        val value = colorState.value
        return value.value.toLong()
    }

    @Benchmark
    open fun updateGenericColor(): Long {
        genericColorState.value = if (genericColorState.value == firstColor) secondColor else firstColor
        val value = genericColorState.value
        return value.value.toLong()
    }

    @Benchmark
    open fun updateHsv(): Long {
        hsvState.value = if (hsvState.value == firstHsv) secondHsv else firstHsv
        val value = hsvState.value
        return value.packedValue
    }

    @Benchmark
    open fun updateGenericHsv(): Long {
        genericHsvState.value = if (genericHsvState.value == firstHsv) secondHsv else firstHsv
        val value = genericHsvState.value
        return value.packedValue
    }

    @Benchmark
    open fun updateDp(): Float {
        dpState.value = if (dpState.value == firstDp) secondDp else firstDp
        val value = dpState.value
        return value.value
    }

    @Benchmark
    open fun updateGenericDp(): Float {
        genericDpState.value = if (genericDpState.value == firstDp) secondDp else firstDp
        val value = genericDpState.value
        return value.value
    }

    @Benchmark
    open fun updateOffset(): Float {
        offsetState.value = if (offsetState.value == firstOffset) secondOffset else firstOffset
        val value = offsetState.value
        return value.x + value.y
    }

    @Benchmark
    open fun updateGenericOffset(): Float {
        genericOffsetState.value = if (genericOffsetState.value == firstOffset) secondOffset else firstOffset
        val value = genericOffsetState.value
        return value.x + value.y
    }

    @Benchmark
    open fun updateIntOffset(): Int {
        intOffsetState.value = if (intOffsetState.value == firstIntOffset) secondIntOffset else firstIntOffset
        val value = intOffsetState.value
        return value.x + value.y
    }

    @Benchmark
    open fun updateGenericIntOffset(): Int {
        genericIntOffsetState.value = if (genericIntOffsetState.value == firstIntOffset) secondIntOffset else firstIntOffset
        val value = genericIntOffsetState.value
        return value.x + value.y
    }

    @Benchmark
    open fun updateDpOffset(): Float {
        dpOffsetState.value = if (dpOffsetState.value == firstDpOffset) secondDpOffset else firstDpOffset
        val value = dpOffsetState.value
        return value.x.value + value.y.value
    }

    @Benchmark
    open fun updateGenericDpOffset(): Float {
        genericDpOffsetState.value = if (genericDpOffsetState.value == firstDpOffset) secondDpOffset else firstDpOffset
        val value = genericDpOffsetState.value
        return value.x.value + value.y.value
    }

    @Benchmark
    open fun updateSize(): Float {
        sizeState.value = if (sizeState.value == firstSize) secondSize else firstSize
        val value = sizeState.value
        return value.width + value.height
    }

    @Benchmark
    open fun updateGenericSize(): Float {
        genericSizeState.value = if (genericSizeState.value == firstSize) secondSize else firstSize
        val value = genericSizeState.value
        return value.width + value.height
    }

    @Benchmark
    open fun updateIntSize(): Int {
        intSizeState.value = if (intSizeState.value == firstIntSize) secondIntSize else firstIntSize
        val value = intSizeState.value
        return value.width + value.height
    }

    @Benchmark
    open fun updateGenericIntSize(): Int {
        genericIntSizeState.value = if (genericIntSizeState.value == firstIntSize) secondIntSize else firstIntSize
        val value = genericIntSizeState.value
        return value.width + value.height
    }

    @Benchmark
    open fun updateDpSize(): Float {
        dpSizeState.value = if (dpSizeState.value == firstDpSize) secondDpSize else firstDpSize
        val value = dpSizeState.value
        return value.width.value + value.height.value
    }

    @Benchmark
    open fun updateGenericDpSize(): Float {
        genericDpSizeState.value = if (genericDpSizeState.value == firstDpSize) secondDpSize else firstDpSize
        val value = genericDpSizeState.value
        return value.width.value + value.height.value
    }
}
