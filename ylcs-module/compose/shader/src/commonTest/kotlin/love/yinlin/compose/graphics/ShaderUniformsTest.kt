package love.yinlin.compose.graphics

import androidx.compose.ui.geometry.Size
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ShaderUniformsTest {
    @Test
    fun arraysAreCapturedAndUpdatingANameReplacesItsBinding() {
        val samples: FloatArray = [1f, 2f, 3f]
        val uniforms = ShaderUniforms()
        uniforms.floatArray("samples", samples)
        samples[0] = 40f
        uniforms.float("time", 1f)
        uniforms.float("time", 2f)

        val bindings = uniforms.snapshot()
        val capturedSamples = bindings.single { it.name == "samples" }
        val updatedTime = bindings.single { it.name == "time" }
        assertContentEquals([1f, 2f, 3f], capturedSamples.values(Size.Zero))
        assertContentEquals([2f], updatedTime.values(Size.Zero))
        assertFailsWith<IllegalArgumentException> { uniforms.floatArray("empty", []) }
    }

    @Test
    fun resolutionUniformsAreEvaluatedForEachDrawSize() {
        val uniforms = ShaderUniforms()
        uniforms.resolutionWithAspectRatio("size")
        val uniform = uniforms.snapshot().single()

        assertTrue(uniform.dependsOnSize)
        assertContentEquals([200f, 100f, 2f], uniform.values(Size(200f, 100f)))
        assertContentEquals([100f, 200f, 0.5f], uniform.values(Size(100f, 200f)))
    }
}
