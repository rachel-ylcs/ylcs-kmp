package love.yinlin.compose.ui.text

import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RichParserTest {
    @Test
    fun decodesStyledChildrenAndLineBreaksFromStoredRichText() {
        val encoded = """{"t":"r","m":[{"t":"s","s":18,"b":true,"m":["inside"]},null,"after"]}"""
        val nodes = RichParser.Default.parse(encoded).items

        assertEquals(3, nodes.size)
        val styled = assertIs<RichNodeStyle>(nodes[0])
        assertTrue(styled.bold)
        assertEquals(18.sp, styled.fontSize)
        assertEquals("inside", assertIs<RichNodeText>(styled.items.single()).text)
        assertEquals(RichNodeBr, nodes[1])
        assertEquals("after", assertIs<RichNodeText>(nodes[2]).text)
    }

    @Test
    fun malformedRichJsonProducesAnEmptyTree() {
        assertTrue(RichParser.Default.parse("{invalid-json}").items.isEmpty())
    }
}
