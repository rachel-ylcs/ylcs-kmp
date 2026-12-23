package love.yinlin.foundation.parser.svg

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import love.yinlin.foundation.parser.xml.XmlConfiguration
import love.yinlin.foundation.parser.xml.XmlParseException

class TestSvg {
    private fun assertClose(expected: Double, actual: Double) {
        assertTrue(abs(expected - actual) < 1e-9, "Expected $expected but was $actual")
    }

    private fun pathOf(source: String): SvgPath = Svg.parse("<svg>$source</svg>").children.single() as SvgPath

    @Test
    fun parsesDocumentStructureAndAllBasicShapes() {
        val source = """
            <svg xmlns="http://www.w3.org/2000/svg" width="100px" height="50" viewBox="0 0 100 50" preserveAspectRatio="xMidYMid meet" id="root" transform="translate(10 20) scale(2)">
              <g id="layer" fill="red" stroke="#000" stroke-width="2" opacity="0.5" transform="rotate(45 50 50)">
                <rect x="1" y="2" width="3" height="4" rx="1"/>
                <circle cx="5" cy="6" r="7"/>
                <ellipse cx="8" cy="9" rx="10" ry="11"/>
                <line x1="1" y1="2" x2="3" y2="4"/>
                <polyline points="0,0 10,10 20,0"/>
                <polygon points="0 0 5 0 5 5"/>
                <path d="M0 0 L10 10 H20 V30 C1 2 3 4 5 6 S7 8 9 10 Q1 2 3 4 T5 6 A25 25 0 0 1 50 50 Z"/>
              </g>
              <defs><path d="M0 0 L1 1"/></defs>
              <foreign:element xmlns:foreign="urn:f"><path d="M0 0"/></foreign:element>
            </svg>
        """.trimIndent()
        val document = Svg.parse(source)
        assertEquals(SvgViewBox(0.0, 0.0, 100.0, 50.0), document.viewBox)
        assertEquals(SvgLength(100.0, SvgLengthUnit.Px), document.width)
        assertEquals(SvgLength(50.0), document.height)
        assertEquals("xMidYMid meet", document.preserveAspectRatio)
        assertEquals("root", document.root.id)
        assertEquals(1, document.children.size)
        assertEquals(2, document.root.transform.operations.size)
        assertEquals(SvgTransformOperation.Translate(10.0, 20.0), document.root.transform.operations[0])
        assertEquals(SvgTransformOperation.Scale(2.0, 2.0), document.root.transform.operations[1])
        val rootPoint = document.root.transform.matrix.apply(1.0, 1.0)
        assertClose(12.0, rootPoint.x)
        assertClose(22.0, rootPoint.y)

        val group = document.children.single() as SvgGroup
        assertEquals("layer", group.id)
        assertEquals(SvgStyle(fill = "red", stroke = "#000", strokeWidth = SvgLength(2.0), opacity = 0.5), group.style)
        assertEquals(SvgTransformOperation.Rotate(45.0, 50.0, 50.0), group.transform.operations.single())
        assertEquals(7, group.children.size)

        val rect = group.children[0] as SvgRect
        assertEquals(SvgRect(SvgLength(1.0), SvgLength(2.0), SvgLength(3.0), SvgLength(4.0), SvgLength(1.0), SvgLength(1.0)), rect)

        val circle = group.children[1] as SvgCircle
        assertEquals(SvgLength(5.0), circle.cx)
        assertEquals(SvgLength(6.0), circle.cy)
        assertEquals(SvgLength(7.0), circle.r)

        val ellipse = group.children[2] as SvgEllipse
        assertEquals(SvgEllipse(SvgLength(8.0), SvgLength(9.0), SvgLength(10.0), SvgLength(11.0)), ellipse)

        val line = group.children[3] as SvgLine
        assertEquals(SvgLength(1.0), line.x1)
        assertEquals(SvgLength(4.0), line.y2)

        val polyline = group.children[4] as SvgPolyline
        assertEquals([SvgPoint(0.0, 0.0), SvgPoint(10.0, 10.0), SvgPoint(20.0, 0.0)], polyline.points)

        val polygon = group.children[5] as SvgPolygon
        assertEquals([SvgPoint(0.0, 0.0), SvgPoint(5.0, 0.0), SvgPoint(5.0, 5.0)], polygon.points)

        val path = group.children[6] as SvgPath
        assertEquals(
            [
                SvgPathCommand.MoveTo(0.0, 0.0),
                SvgPathCommand.LineTo(10.0, 10.0),
                SvgPathCommand.HorizontalTo(20.0),
                SvgPathCommand.VerticalTo(30.0),
                SvgPathCommand.CurveTo(1.0, 2.0, 3.0, 4.0, 5.0, 6.0),
                SvgPathCommand.SmoothCurveTo(7.0, 8.0, 9.0, 10.0),
                SvgPathCommand.QuadraticTo(1.0, 2.0, 3.0, 4.0),
                SvgPathCommand.SmoothQuadraticTo(5.0, 6.0),
                SvgPathCommand.ArcTo(25.0, 25.0, 0.0, false, true, 50.0, 50.0),
                SvgPathCommand.ClosePath,
            ],
            path.commands,
        )
    }

    @Test
    fun parsesRelativePathCommandsImplicitRepetitionAndNumberForms() {
        val relative = pathOf("<path d=\"M0 0 10 10 20 20 m1 2 3 4 l-1-2 h5 v-3 c1 2 3 4 5 6 s7 8 9 10 q1 2 3 4 t5 6 a2 3 0 10 4 5 z\"/>")
        assertEquals(
            [
                SvgPathCommand.MoveTo(0.0, 0.0),
                SvgPathCommand.LineTo(10.0, 10.0),
                SvgPathCommand.LineTo(20.0, 20.0),
                SvgPathCommand.MoveTo(1.0, 2.0, true),
                SvgPathCommand.LineTo(3.0, 4.0, true),
                SvgPathCommand.LineTo(-1.0, -2.0, true),
                SvgPathCommand.HorizontalTo(5.0, true),
                SvgPathCommand.VerticalTo(-3.0, true),
                SvgPathCommand.CurveTo(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, true),
                SvgPathCommand.SmoothCurveTo(7.0, 8.0, 9.0, 10.0, true),
                SvgPathCommand.QuadraticTo(1.0, 2.0, 3.0, 4.0, true),
                SvgPathCommand.SmoothQuadraticTo(5.0, 6.0, true),
                SvgPathCommand.ArcTo(2.0, 3.0, 0.0, true, false, 4.0, 5.0, true),
                SvgPathCommand.ClosePath,
            ],
            relative.commands,
        )

        val numeric = pathOf("<path d=\"M1e2-3.5e-1L.5.5 1,2\"/>")
        assertEquals(
            [
                SvgPathCommand.MoveTo(100.0, -0.35),
                SvgPathCommand.LineTo(0.5, 0.5),
                SvgPathCommand.LineTo(1.0, 2.0),
            ],
            numeric.commands,
        )

        val arcWithComma = pathOf("<path d=\"M0 0 A 25 25 0 0,1 25 25\"/>")
        assertEquals([SvgPathCommand.MoveTo(0.0, 0.0), SvgPathCommand.ArcTo(25.0, 25.0, 0.0, false, true, 25.0, 25.0)], arcWithComma.commands)
        assertEquals([], pathOf("<path d=\"\"/>").commands)
    }

    @Test
    fun rejectsMalformedPathsAndEnforcesCommandLimit() {
        val invalid = [
            "<path d=\"L1 1\"/>",
            "<path d=\"M0\"/>",
            "<path d=\"M0 0 L\"/>",
            "<path d=\"M0 0 Z 1 2\"/>",
            "<path d=\"M0 0 X\"/>",
            "<path d=\"A -1 1 0 0 1 2 2\"/>",
            "<path d=\"A 1 1 0 2 1 2 2\"/>",
            "<path d=\"M0 0 C1 2 3\"/>",
        ]
        for (element in invalid) assertFailsWith<SvgParseException>("Expected failure for $element") { pathOf(element) }
        assertFailsWith<SvgParseException> {
            Svg(SvgConfiguration(maxPathCommands = 2)).parse("<svg><path d=\"M0 0 L1 1 L2 2\"/></svg>")
        }
    }

    @Test
    fun parsesTransformsAndComposesMatrices() {
        fun transform(source: String): SvgTransform = Svg.parse("<svg>$source</svg>").children.single().transform

        val composed = transform("<path d=\"M0 0\" transform=\"translate(10 20) scale(2)\"/>")
        assertEquals(2, composed.operations.size)
        assertClose(12.0, composed.matrix.apply(1.0, 1.0).x)
        assertClose(22.0, composed.matrix.apply(1.0, 1.0).y)

        val matrix = transform("<path d=\"M0 0\" transform=\"matrix(2 0 0 2 5 6)\"/>")
        assertEquals(SvgMatrix(2.0, 0.0, 0.0, 2.0, 5.0, 6.0), matrix.matrix)
        assertClose(7.0, matrix.matrix.apply(1.0, 1.0).x)
        assertClose(8.0, matrix.matrix.apply(1.0, 1.0).y)

        val scaled = transform("<path d=\"M0 0\" transform=\"scale(2, 3)\"/>")
        assertClose(2.0, scaled.matrix.apply(1.0, 1.0).x)
        assertClose(3.0, scaled.matrix.apply(1.0, 1.0).y)
        assertEquals(SvgTransformOperation.Scale(2.0, 2.0), transform("<path d=\"M0 0\" transform=\"scale(2)\"/>").operations.single())

        val rotated = transform("<path d=\"M0 0\" transform=\"rotate(90)\"/>")
        val rotatedPoint = rotated.matrix.apply(1.0, 0.0)
        assertClose(0.0, rotatedPoint.x)
        assertClose(1.0, rotatedPoint.y)
        val centered = transform("<path d=\"M0 0\" transform=\"rotate(90 10 20)\"/>")
        val center = centered.matrix.apply(10.0, 20.0)
        assertClose(10.0, center.x)
        assertClose(20.0, center.y)

        val skewedX = transform("<path d=\"M0 0\" transform=\"skewX(45)\"/>").matrix.apply(0.0, 1.0)
        assertClose(1.0, skewedX.x)
        assertClose(1.0, skewedX.y)
        val skewedY = transform("<path d=\"M0 0\" transform=\"skewY(-45)\"/>").matrix.apply(1.0, 0.0)
        assertClose(1.0, skewedY.x)
        assertClose(-1.0, skewedY.y)

        val list = transform("<path d=\"M0 0\" transform=\"translate(1,2), rotate(30 5 6) skewX(10)\"/>")
        assertEquals(3, list.operations.size)
        assertTrue(transform("<path d=\"M0 0\"/>").isIdentity)
        assertTrue(transform("<path d=\"M0 0\" transform=\"\"/>").isIdentity)
    }

    @Test
    fun rejectsMalformedTransforms() {
        val invalid = ["unknown(1)", "translate()", "translate(1 2 3)", "matrix(1 2 3 4 5)", "rotate(1 2)", "skewX()", "scale(1 2", "translate 1 2", "rotate(1,2,3,4)"]
        for (transform in invalid) {
            assertFailsWith<SvgParseException>("Expected failure for '$transform'") {
                Svg.parse("<svg><path d=\"M0 0\" transform=\"$transform\"/></svg>")
            }
        }
    }

    @Test
    fun parsesLengthsUnitsStylesAndViewBox() {
        val document = Svg.parse("<svg width=\"50%\" height=\"10em\" viewBox=\"-10,-20 300 400\"><rect width=\"2cm\" height=\"3mm\"/></svg>")
        assertEquals(SvgLength(50.0, SvgLengthUnit.Percent), document.width)
        assertEquals(SvgLength(10.0, SvgLengthUnit.Em), document.height)
        assertEquals(SvgViewBox(-10.0, -20.0, 300.0, 400.0), document.viewBox)
        val rect = document.children.single() as SvgRect
        assertEquals(SvgLength(2.0, SvgLengthUnit.Cm), rect.width)
        assertEquals(SvgLength(3.0, SvgLengthUnit.Mm), rect.height)
        assertEquals(SvgLength(0.0), rect.x)
        assertEquals(SvgLength(0.0), rect.y)
        assertNull(rect.rx)
        assertNull(rect.ry)

        val rects = Svg.parse(
            "<svg><rect width=\"1\" height=\"1\" ry=\"2\" fill=\"red\" stroke-width=\"1\" style=\"fill: blue; stroke: green; stroke-width: 2; stroke-dasharray: 5 2; stroke-linecap: round; stroke-linejoin: bevel; stroke-miterlimit: 4; fill-opacity: 50%; opacity: 0.25; unknown: x\"/>"
            + "<rect width=\"1\" height=\"1\" rx=\"3\"/><rect width=\"1\" height=\"1\" stroke-dasharray=\"none\"/></svg>",
        ).children
        val styled = rects[0] as SvgRect
        assertEquals(SvgLength(2.0), styled.rx)
        assertEquals(SvgLength(2.0), styled.ry)
        assertEquals(
            SvgStyle(
                fill = "blue",
                fillOpacity = 0.5,
                stroke = "green",
                strokeWidth = SvgLength(2.0),
                strokeLineCap = "round",
                strokeLineJoin = "bevel",
                strokeMiterLimit = 4.0,
                strokeDashArray = [SvgLength(5.0), SvgLength(2.0)],
                opacity = 0.25,
            ),
            styled.style,
        )
        val rxOnly = rects[1] as SvgRect
        assertEquals(SvgLength(3.0), rxOnly.rx)
        assertEquals(SvgLength(3.0), rxOnly.ry)
        assertNull((rects[2] as SvgRect).style.strokeDashArray)
    }

    @Test
    fun rejectsInvalidSvgValuesAndRequiredAttributes() {
        val invalid = [
            "<svg viewBox=\"0 0 0 10\"/>",
            "<svg viewBox=\"1 2 3\"/>",
            "<svg viewBox=\"0 0 10 10 5\"/>",
            "<svg viewBox=\"0 0 -10 10\"/>",
            "<svg width=\"-1\"/>",
            "<svg width=\"10foo\"/>",
            "<svg><rect height=\"2\"/></svg>",
            "<svg><rect width=\"-1\" height=\"2\"/></svg>",
            "<svg><rect width=\"1\" height=\"2\" rx=\"-1\"/></svg>",
            "<svg><circle cx=\"1\"/></svg>",
            "<svg><circle r=\"-1\"/></svg>",
            "<svg><ellipse rx=\"1\"/></svg>",
            "<svg><ellipse rx=\"-1\" ry=\"1\"/></svg>",
            "<svg><path/></svg>",
            "<svg><polyline/></svg>",
            "<svg><polygon points=\"1 2 3\"/></svg>",
            "<svg><polyline points=\"1 2 3 4\" style=\"opacity: nope\"/></svg>",
            "<svg><rect width=\"1\" height=\"1\" stroke-width=\"-1\"/></svg>",
            "<svg><rect width=\"1\" height=\"1\" stroke-dasharray=\"1 foo\"/></svg>",
        ]
        for (source in invalid) assertFailsWith<SvgParseException>("Expected failure for $source") { Svg.parse(source) }

        val rootError = assertFailsWith<SvgParseException> { Svg.parse("<g/>") }
        assertEquals(1, rootError.line)
        assertEquals(1, rootError.column)
        assertEquals(0, rootError.offset)
        assertFailsWith<SvgParseException> { Svg.parse("<svg xmlns=\"urn:other\"/>") }
        assertFailsWith<XmlParseException> { Svg.parse("<svg><g></svg>") }
    }

    @Test
    fun enforcesElementAndXmlLimits() {
        val tooMany = assertFailsWith<SvgParseException> {
            Svg(SvgConfiguration(maxElements = 2)).parse("<svg><g><path d=\"M0 0\"/></g></svg>")
        }
        assertEquals(1, tooMany.line)
        assertEquals(9, tooMany.column)
        assertEquals(8, tooMany.offset)

        assertFailsWith<XmlParseException> {
            Svg(SvgConfiguration(xml = XmlConfiguration(maxDepth = 2))).parse("<svg><g><path d=\"M0 0\"/></g></svg>")
        }
        assertFailsWith<IllegalArgumentException> { SvgConfiguration(maxElements = 0) }
        assertFailsWith<IllegalArgumentException> { SvgConfiguration(maxPathCommands = 0) }
        assertFailsWith<IllegalArgumentException> { SvgViewBox(0.0, 0.0, 0.0, 1.0) }
        assertFailsWith<IllegalArgumentException> { SvgRect(SvgLength(0.0), SvgLength(0.0), SvgLength(-1.0), SvgLength(1.0)) }
    }

    @Test
    fun writesNormalizedSvgAndRoundTrips() {
        val source = """
            <svg xmlns="http://www.w3.org/2000/svg" width="50%" height="10em" viewBox="-10 -20 300 400" preserveAspectRatio="none" id="root&amp;&quot;x" fill="red" stroke-width="1.5">
              <g id="layer" transform="translate(10 20) scale(2) rotate(45 50 50)" style="fill: blue; stroke: green; stroke-dasharray: 5 2; opacity: 50%">
                <rect x="1" y="2" width="3" height="4" rx="1"/>
                <circle cx="5" cy="6" r="7"/>
                <ellipse cx="8" cy="9" rx="10" ry="11"/>
                <line x1="1" y1="2" x2="3" y2="4"/>
                <polyline points="0,0 10,10 20,0"/>
                <polygon points="0 0 5 0 5 5"/>
                <path d="M0 0 L10 10 h2 v3 c1 2 3 4 5 6 s7 8 9 10 q1 2 3 4 t5 6 a25 25 0 0 1 50 50 z"/>
              </g>
            </svg>
        """.trimIndent()
        val document = Svg.parse(source)
        val encoded = Svg.encodeToString(document)
        assertTrue(encoded.startsWith("<svg xmlns=\"http://www.w3.org/2000/svg\""))
        assertTrue(encoded.contains("id=\"root&amp;&quot;x\""))
        assertEquals(document, Svg.parse(encoded))
        assertEquals(document, SvgDocument.Serializer.decode(SvgDocument.Serializer.encode(document)))
        assertEquals(Svg.parse("<svg/>"), Svg.parse("<svg/>".encodeToByteArray()))
    }
}
