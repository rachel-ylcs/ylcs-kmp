package love.yinlin.compose.image.loader

import kotlinx.coroutines.test.runTest
import love.yinlin.compose.image.core.ImageDecoder
import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.ImageInputResult
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.core.ImageSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

class ImageFormatRegistryTest {
    @Test
    fun followsPriorityChainsAndFallsBackWhenEarlierFormatsRejectTheInput() = runTest {
        val base = ProbeGroup(matches = true)
        val extension = ProbeFormat(matches = true, detectBefore = [base], detectionGroups = [base])
        val specialized = ProbeFormat(matches = true, detectBefore = [extension], detectionGroups = [base])
        val unrelated = ProbeFormat(matches = true)
        val registry = ImageFormatRegistry([base, unrelated, extension, specialized])

        assertSame(specialized, registry.detect(UnusedProbe))
        specialized.matches = false
        assertSame(extension, registry.detect(UnusedProbe))
        extension.matches = false
        assertSame(base, registry.detect(UnusedProbe))
        base.matches = false
        assertSame(unrelated, registry.detect(UnusedProbe))
    }

    @Test
    fun rejectsTheFirstExtensionThenSelectsTheNextOneWithoutProbingOtherGroups() = runTest {
        val webp = ProbeGroup(matches = true)
        val png = ProbeGroup(matches = true)
        val animated = ProbeFormat(detectBefore = [webp], detectionGroups = [webp])
        val customPng = ProbeFormat(matches = true, detectBefore = [png], detectionGroups = [png])
        val customWebp = ProbeFormat(matches = true, detectBefore = [webp], detectionGroups = [webp])
        val registry = ImageFormatRegistry([webp, png, animated, customPng, customWebp])

        assertSame(customWebp, registry.detect(UnusedProbe))
        assertEquals(1, webp.probes)
        assertEquals(1, animated.probes)
        assertEquals(0, png.probes)
        assertEquals(0, customPng.probes)
    }

    @Test
    fun supportsMembershipInMultipleGroupsAndAnExplicitUngroupedFallback() = runTest {
        val first = ProbeGroup(matches = false)
        val second = ProbeGroup(matches = true)
        val extension = object : ProbeFormat(matches = true, detectBefore = [first, second], detectionGroups = [first, second]) {
            override val detectOutsideGroups = true
        }
        val registry = ImageFormatRegistry([first, second, extension])

        assertSame(extension, registry.detect(UnusedProbe))
        first.matches = true
        second.matches = false
        assertSame(extension, registry.detect(UnusedProbe))
        first.matches = false
        assertSame(extension, registry.detect(UnusedProbe))
        assertEquals(3, extension.probes)
    }

    @Test
    fun rejectsAPriorityEdgeBetweenDifferentGroups() {
        val first = ProbeGroup(matches = true)
        val second = ProbeGroup(matches = true)
        val extension = ProbeFormat(detectBefore = [second], detectionGroups = [first])

        assertFailsWith<IllegalArgumentException> { ImageFormatRegistry([first, second, extension]) }
    }

    @Test
    fun keepsTheBaseOrderForUnrelatedFormatsAndOnlyProbesRegisteredInstancesOnce() = runTest {
        val unregistered = ProbeFormat(matches = true)
        val base = ProbeFormat(matches = true)
        val extension = ProbeFormat(matches = true, detectBefore = [unregistered])
        val registry = ImageFormatRegistry([base, extension, extension])

        assertSame(base, registry.detect(UnusedProbe))
        assertEquals(0, extension.probes)
        base.matches = false
        extension.matches = false
        assertNull(registry.detect(UnusedProbe))
        assertEquals(1, extension.probes)
        assertEquals(0, unregistered.probes)
    }

    @Test
    fun rejectsPriorityCyclesAtRegistration() {
        val first = ProbeFormat()
        val second = ProbeFormat(detectBefore = [first])
        first.detectBefore = [second]

        assertFailsWith<IllegalArgumentException> { ImageFormatRegistry([first, second]) }
    }
}

private open class ProbeFormat(
    var matches: Boolean = false,
    override var detectBefore: List<ImageFormat> = [],
    override val detectionGroups: List<ImageFormatGroup> = [],
) : ImageFormat {
    var probes = 0
        private set

    override suspend fun detect(probe: ImageProbe): Boolean {
        probes++
        return matches
    }

    override fun create(): ImageDecoder = error("Decoding is outside this test")
}

private class ProbeGroup(matches: Boolean) : ProbeFormat(matches), ImageFormatGroup

private object UnusedProbe : ImageProbe {
    override val source: ImageSource get() = error("Source is outside this test")
    override suspend fun input(index: Int, cacheEncoded: Boolean): ImageInputResult = error("Input is outside this test")
}
