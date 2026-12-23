package love.yinlin.foundation.parser.svg

import love.yinlin.foundation.parser.xml.Xml
import love.yinlin.foundation.parser.xml.XmlEvent
import love.yinlin.foundation.parser.xml.XmlPosition

internal class SvgParser(private val source: String, private val configuration: SvgConfiguration) {
    private val reader = Xml(configuration.xml).reader(source)
    private var elementCount = 0

    fun parse(): SvgDocument {
        val event = reader.next()
        val root = event as? XmlEvent.StartElement ?: svgFail("SVG document must start with an <svg> root element", event?.position ?: reader.position)
        if (root.name.localName != "svg" || !isSvgNamespace(root.name.namespaceUri)) svgFail("Root element must be <svg>", root.position)
        countElement(root.position)
        return buildRoot(root)
    }

    private fun buildRoot(event: XmlEvent.StartElement): SvgDocument {
        val viewBox = attribute(event, "viewBox")?.let { SvgValueParser.parseViewBox(it, event.position) }
        val width = parseNonNegativeLength(event, "width", required = false)
        val height = parseNonNegativeLength(event, "height", required = false)
        val preserveAspectRatio = attributeToken(event, "preserveAspectRatio")
        val common = parseCommon(event)
        val children = if (event.empty) [] else readChildren()
        return SvgDocument(viewBox, width, height, preserveAspectRatio, SvgGroup(children, common.id, common.transform, common.style))
    }

    private fun readChildren(): List<SvgElement> {
        val children = ArrayList<SvgElement>()
        while (true) {
            val event = reader.next() ?: svgFail("Unexpected end of SVG document", reader.position)
            when (event) {
                is XmlEvent.StartElement -> parseElement(event)?.let { children += it }
                is XmlEvent.EndElement -> return children
                else -> Unit
            }
        }
    }

    private fun parseElement(event: XmlEvent.StartElement): SvgElement? {
        countElement(event.position)
        if (!isSvgNamespace(event.name.namespaceUri)) {
            skipContent(event)
            return null
        }

        val position = event.position
        return when (event.name.localName) {
            "g" -> {
                val common = parseCommon(event)
                val children = if (event.empty) [] else readChildren()
                SvgGroup(children, common.id, common.transform, common.style)
            }
            "svg" -> {
                val common = parseCommon(event)
                val viewBox = attribute(event, "viewBox")?.let { SvgValueParser.parseViewBox(it, position) }
                val width = parseNonNegativeLength(event, "width", required = false)
                val height = parseNonNegativeLength(event, "height", required = false)
                val x = parseLengthAttribute(event, "x") ?: SvgLength(0.0)
                val y = parseLengthAttribute(event, "y") ?: SvgLength(0.0)
                val preserveAspectRatio = attributeToken(event, "preserveAspectRatio")
                val children = if (event.empty) [] else readChildren()
                SvgNestedSvg(children, x, y, width, height, viewBox, preserveAspectRatio, common.id, common.transform, common.style)
            }
            "defs" -> {
                val common = parseCommon(event)
                val children = if (event.empty) [] else readChildren()
                SvgDefs(children, common.id, common.transform, common.style)
            }
            "symbol" -> {
                val common = parseCommon(event)
                val viewBox = attribute(event, "viewBox")?.let { SvgValueParser.parseViewBox(it, position) }
                val preserveAspectRatio = attributeToken(event, "preserveAspectRatio")
                val width = parseNonNegativeLength(event, "width", required = false)
                val height = parseNonNegativeLength(event, "height", required = false)
                val refX = parseNumberAttribute(event, "refX")
                val refY = parseNumberAttribute(event, "refY")
                val children = if (event.empty) [] else readChildren()
                SvgSymbol(children, viewBox, preserveAspectRatio, width, height, refX, refY, common.id, common.transform, common.style)
            }
            "a" -> {
                val common = parseCommon(event)
                val href = hrefAttribute(event)
                val target = attributeToken(event, "target")
                val download = attributeToken(event, "download")
                val children = if (event.empty) [] else readChildren()
                SvgAnchor(children, href, target, download, common.id, common.transform, common.style)
            }
            "switch" -> {
                val common = parseCommon(event)
                val children = if (event.empty) [] else readChildren()
                SvgSwitch(children, common.id, common.transform, common.style)
            }
            "title" -> SvgTitle(if (event.empty) "" else readPlainText())
            "desc" -> SvgDesc(if (event.empty) "" else readPlainText())
            "metadata" -> SvgMetadata(if (event.empty) "" else readPlainText())
            "text" -> parseText(event)
            "image" -> {
                val href = hrefAttribute(event) ?: svgFail("Element <image> requires an 'href' attribute", position)
                val x = parseLengthAttribute(event, "x") ?: SvgLength(0.0)
                val y = parseLengthAttribute(event, "y") ?: SvgLength(0.0)
                val width = parseNonNegativeLength(event, "width", required = false)
                val height = parseNonNegativeLength(event, "height", required = false)
                val preserveAspectRatio = attributeToken(event, "preserveAspectRatio")
                val crossOrigin = attributeToken(event, "crossorigin")
                val common = parseCommon(event)
                skipContent(event)
                SvgImage(href, x, y, width, height, preserveAspectRatio, crossOrigin, common.id, common.transform, common.style)
            }
            "use" -> {
                val href = hrefAttribute(event) ?: svgFail("Element <use> requires an 'href' attribute", position)
                val x = parseLengthAttribute(event, "x") ?: SvgLength(0.0)
                val y = parseLengthAttribute(event, "y") ?: SvgLength(0.0)
                val width = parseNonNegativeLength(event, "width", required = false)
                val height = parseNonNegativeLength(event, "height", required = false)
                val common = parseCommon(event)
                skipContent(event)
                SvgUse(href, x, y, width, height, common.id, common.transform, common.style)
            }
            "linearGradient" -> {
                val gradientTransform = attribute(event, "gradientTransform")?.let { SvgTransformParser.parse(it, position) } ?: SvgTransform.Identity
                val gradientUnits = attributeToken(event, "gradientUnits")
                val spreadMethod = attributeToken(event, "spreadMethod")
                val href = hrefAttribute(event)
                val x1 = parseLengthAttribute(event, "x1")
                val y1 = parseLengthAttribute(event, "y1")
                val x2 = parseLengthAttribute(event, "x2")
                val y2 = parseLengthAttribute(event, "y2")
                val common = parseCommon(event)
                val children = if (event.empty) [] else readChildren()
                SvgLinearGradient(children, x1, y1, x2, y2, gradientUnits, gradientTransform, spreadMethod, href, common.id, common.transform, common.style)
            }
            "radialGradient" -> {
                val gradientTransform = attribute(event, "gradientTransform")?.let { SvgTransformParser.parse(it, position) } ?: SvgTransform.Identity
                val gradientUnits = attributeToken(event, "gradientUnits")
                val spreadMethod = attributeToken(event, "spreadMethod")
                val href = hrefAttribute(event)
                val cx = parseLengthAttribute(event, "cx")
                val cy = parseLengthAttribute(event, "cy")
                val r = parseLengthAttribute(event, "r")?.let { SvgValueParser.requireNonNegative(it, "r", position) }
                val fx = parseLengthAttribute(event, "fx")
                val fy = parseLengthAttribute(event, "fy")
                val fr = parseLengthAttribute(event, "fr")?.let { SvgValueParser.requireNonNegative(it, "fr", position) }
                val common = parseCommon(event)
                val children = if (event.empty) [] else readChildren()
                SvgRadialGradient(children, cx, cy, r, fx, fy, fr, gradientUnits, gradientTransform, spreadMethod, href, common.id, common.transform, common.style)
            }
            "stop" -> {
                val offset = attribute(event, "offset")?.let { SvgValueParser.parseOffset(it, position) } ?: 0.0
                val common = parseCommon(event)
                skipContent(event)
                SvgGradientStop(offset, common.id, common.transform, common.style)
            }
            "clipPath" -> {
                val common = parseCommon(event)
                val clipPathUnits = attributeToken(event, "clipPathUnits")
                val children = if (event.empty) [] else readChildren()
                SvgClipPath(children, clipPathUnits, common.id, common.transform, common.style)
            }
            "mask" -> {
                val x = parseLengthAttribute(event, "x")
                val y = parseLengthAttribute(event, "y")
                val width = parseLengthAttribute(event, "width")
                val height = parseLengthAttribute(event, "height")
                val maskUnits = attributeToken(event, "maskUnits")
                val maskContentUnits = attributeToken(event, "maskContentUnits")
                val common = parseCommon(event)
                val children = if (event.empty) [] else readChildren()
                SvgMask(children, x, y, width, height, maskUnits, maskContentUnits, common.id, common.transform, common.style)
            }
            "pattern" -> {
                val x = parseLengthAttribute(event, "x")
                val y = parseLengthAttribute(event, "y")
                val width = parseLengthAttribute(event, "width")
                val height = parseLengthAttribute(event, "height")
                val patternUnits = attributeToken(event, "patternUnits")
                val patternContentUnits = attributeToken(event, "patternContentUnits")
                val patternTransform = attribute(event, "patternTransform")?.let { SvgTransformParser.parse(it, position) } ?: SvgTransform.Identity
                val viewBox = attribute(event, "viewBox")?.let { SvgValueParser.parseViewBox(it, position) }
                val preserveAspectRatio = attributeToken(event, "preserveAspectRatio")
                val href = hrefAttribute(event)
                val common = parseCommon(event)
                val children = if (event.empty) [] else readChildren()
                SvgPattern(children, x, y, width, height, patternUnits, patternContentUnits, patternTransform, viewBox, preserveAspectRatio, href, common.id, common.transform, common.style)
            }
            "marker" -> {
                val markerWidth = parseLengthAttribute(event, "markerWidth")?.let { SvgValueParser.requireNonNegative(it, "markerWidth", position) }
                val markerHeight = parseLengthAttribute(event, "markerHeight")?.let { SvgValueParser.requireNonNegative(it, "markerHeight", position) }
                val refX = parseNumberAttribute(event, "refX")
                val refY = parseNumberAttribute(event, "refY")
                val orient = attributeToken(event, "orient")
                val markerUnits = attributeToken(event, "markerUnits")
                val viewBox = attribute(event, "viewBox")?.let { SvgValueParser.parseViewBox(it, position) }
                val preserveAspectRatio = attributeToken(event, "preserveAspectRatio")
                val common = parseCommon(event)
                val children = if (event.empty) [] else readChildren()
                SvgMarker(children, markerWidth, markerHeight, refX, refY, orient, markerUnits, viewBox, preserveAspectRatio, common.id, common.transform, common.style)
            }
            "filter" -> {
                val x = parseLengthAttribute(event, "x")
                val y = parseLengthAttribute(event, "y")
                val width = parseLengthAttribute(event, "width")
                val height = parseLengthAttribute(event, "height")
                val filterUnits = attributeToken(event, "filterUnits")
                val primitiveUnits = attributeToken(event, "primitiveUnits")
                val href = hrefAttribute(event)
                val common = parseCommon(event)
                val children = if (event.empty) [] else readChildren()
                SvgFilter(children, x, y, width, height, filterUnits, primitiveUnits, href, common.id, common.transform, common.style)
            }
            "path" -> {
                val data = attribute(event, "d") ?: svgFail("Element <path> requires a 'd' attribute", position)
                val commands = SvgPathParser.parse(data, position, configuration.maxPathCommands)
                val common = parseCommon(event)
                skipContent(event)
                SvgPath(commands, common.id, common.transform, common.style)
            }
            "rect" -> {
                val width = parseNonNegativeLength(event, "width", required = true)!!
                val height = parseNonNegativeLength(event, "height", required = true)!!
                val x = parseLengthAttribute(event, "x") ?: SvgLength(0.0)
                val y = parseLengthAttribute(event, "y") ?: SvgLength(0.0)
                val rx = parseNonNegativeLength(event, "rx", required = false)
                val ry = parseNonNegativeLength(event, "ry", required = false)
                val common = parseCommon(event)
                skipContent(event)
                SvgRect(x, y, width, height, rx ?: ry, ry ?: rx, common.id, common.transform, common.style)
            }
            "circle" -> {
                val radius = parseNonNegativeLength(event, "r", required = true)!!
                val centerX = parseLengthAttribute(event, "cx") ?: SvgLength(0.0)
                val centerY = parseLengthAttribute(event, "cy") ?: SvgLength(0.0)
                val common = parseCommon(event)
                skipContent(event)
                SvgCircle(centerX, centerY, radius, common.id, common.transform, common.style)
            }
            "ellipse" -> {
                val radiusX = parseNonNegativeLength(event, "rx", required = true)!!
                val radiusY = parseNonNegativeLength(event, "ry", required = true)!!
                val centerX = parseLengthAttribute(event, "cx") ?: SvgLength(0.0)
                val centerY = parseLengthAttribute(event, "cy") ?: SvgLength(0.0)
                val common = parseCommon(event)
                skipContent(event)
                SvgEllipse(centerX, centerY, radiusX, radiusY, common.id, common.transform, common.style)
            }
            "line" -> {
                val x1 = parseLengthAttribute(event, "x1") ?: SvgLength(0.0)
                val y1 = parseLengthAttribute(event, "y1") ?: SvgLength(0.0)
                val x2 = parseLengthAttribute(event, "x2") ?: SvgLength(0.0)
                val y2 = parseLengthAttribute(event, "y2") ?: SvgLength(0.0)
                val common = parseCommon(event)
                skipContent(event)
                SvgLine(x1, y1, x2, y2, common.id, common.transform, common.style)
            }
            "polyline" -> {
                val points = SvgValueParser.parsePoints(attribute(event, "points") ?: svgFail("Element <polyline> requires a 'points' attribute", position), position)
                val common = parseCommon(event)
                skipContent(event)
                SvgPolyline(points, common.id, common.transform, common.style)
            }
            "polygon" -> {
                val points = SvgValueParser.parsePoints(attribute(event, "points") ?: svgFail("Element <polygon> requires a 'points' attribute", position), position)
                val common = parseCommon(event)
                skipContent(event)
                SvgPolygon(points, common.id, common.transform, common.style)
            }
            else -> parseRawElement(event)
        }
    }

    private fun parseText(event: XmlEvent.StartElement): SvgText {
        val x = parseLengthListAttribute(event, "x") ?: []
        val y = parseLengthListAttribute(event, "y") ?: []
        val dx = parseLengthListAttribute(event, "dx") ?: []
        val dy = parseLengthListAttribute(event, "dy") ?: []
        val rotate = parseNumberListAttribute(event, "rotate") ?: []
        val textLength = parseLengthAttribute(event, "textLength")?.let { SvgValueParser.requireNonNegative(it, "textLength", event.position) }
        val lengthAdjust = attributeToken(event, "lengthAdjust")
        val common = parseCommon(event)
        val content = if (event.empty) [] else readTextContents()
        return SvgText(content, x, y, dx, dy, rotate, textLength, lengthAdjust, common.id, common.transform, common.style)
    }

    private fun readTextContents(): List<SvgTextContent> {
        val contents = ArrayList<SvgTextContent>()
        while (true) {
            val event = reader.next() ?: svgFail("Unexpected end of SVG document", reader.position)
            when (event) {
                is XmlEvent.Text -> appendText(contents, event.text)
                is XmlEvent.CData -> appendText(contents, event.text)
                is XmlEvent.StartElement -> {
                    countElement(event.position)
                    if (!isSvgNamespace(event.name.namespaceUri)) {
                        skipContent(event)
                        continue
                    }
                    when (event.name.localName) {
                        "tspan" -> contents += parseTextSpan(event)
                        "textPath" -> contents += parseTextPath(event)
                        "a" -> contents += readTextContents()
                        else -> skipContent(event)
                    }
                }
                is XmlEvent.EndElement -> return contents
            }
        }
    }

    private fun appendText(contents: MutableList<SvgTextContent>, text: String) {
        if (text.isEmpty()) return
        val last = contents.lastOrNull()
        if (last is SvgTextLiteral) contents[contents.lastIndex] = SvgTextLiteral(last.text + text)
        else contents += SvgTextLiteral(text)
    }

    private fun parseTextSpan(event: XmlEvent.StartElement): SvgTextSpan {
        val x = parseLengthListAttribute(event, "x") ?: []
        val y = parseLengthListAttribute(event, "y") ?: []
        val dx = parseLengthListAttribute(event, "dx") ?: []
        val dy = parseLengthListAttribute(event, "dy") ?: []
        val rotate = parseNumberListAttribute(event, "rotate") ?: []
        val textLength = parseLengthAttribute(event, "textLength")?.let { SvgValueParser.requireNonNegative(it, "textLength", event.position) }
        val lengthAdjust = attributeToken(event, "lengthAdjust")
        val id = attribute(event, "id")
        val style = parseStyle(event)
        val content = if (event.empty) [] else readTextContents()
        return SvgTextSpan(content, x, y, dx, dy, rotate, textLength, lengthAdjust, id, style)
    }

    private fun parseTextPath(event: XmlEvent.StartElement): SvgTextPath {
        val position = event.position
        val href = hrefAttribute(event) ?: svgFail("Element <textPath> requires an 'href' attribute", position)
        val startOffset = parseLengthAttribute(event, "startOffset")
        val method = attributeToken(event, "method")
        val spacing = attributeToken(event, "spacing")
        val side = attributeToken(event, "side")
        val id = attribute(event, "id")
        val style = parseStyle(event)
        val content = if (event.empty) [] else readTextContents()
        return SvgTextPath(href, content, startOffset, method, spacing, side, id, style)
    }

    private fun readPlainText(): String {
        val builder = StringBuilder()
        while (true) {
            val event = reader.next() ?: svgFail("Unexpected end of SVG document", reader.position)
            when (event) {
                is XmlEvent.Text -> builder.append(event.text)
                is XmlEvent.CData -> builder.append(event.text)
                is XmlEvent.StartElement -> {
                    countElement(event.position)
                    skipContent(event)
                }
                is XmlEvent.EndElement -> return builder.toString()
            }
        }
    }

    private fun parseRawElement(event: XmlEvent.StartElement): SvgRawElement {
        val name = event.name.localName
        val common = parseCommon(event)
        val attributes = LinkedHashMap<String, String>()
        for (attribute in event.attributes) {
            if (attribute.isNamespaceDeclaration || attribute.name.prefix != null) continue
            val attributeName = attribute.name.localName
            if (attributeName in RAW_SKIPPED_ATTRIBUTES || attributeName in PRESENTATION_ATTRIBUTES) continue
            attributes[attributeName] = attribute.value
        }
        if (event.empty) return SvgRawElement(name, attributes, [], null, common.id, common.transform, common.style)
        val children = ArrayList<SvgElement>()
        val text = StringBuilder()
        while (true) {
            val next = reader.next() ?: svgFail("Unexpected end of SVG document", reader.position)
            when (next) {
                is XmlEvent.Text -> text.append(next.text)
                is XmlEvent.CData -> text.append(next.text)
                is XmlEvent.StartElement -> parseElement(next)?.let { children += it }
                is XmlEvent.EndElement -> break
            }
        }
        return SvgRawElement(name, attributes, children, text.toString().takeIf { it.isNotEmpty() }, common.id, common.transform, common.style)
    }

    private fun parseLengthAttribute(event: XmlEvent.StartElement, name: String): SvgLength? =
        attribute(event, name)?.let { SvgValueParser.parseLength(it, event.position) }

    private fun parseLengthListAttribute(event: XmlEvent.StartElement, name: String): List<SvgLength>? =
        attribute(event, name)?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseLengthList(it, event.position) }

    private fun parseNumberListAttribute(event: XmlEvent.StartElement, name: String): List<Double>? =
        attribute(event, name)?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseNumberList(it, event.position) }

    private fun parseNumberAttribute(event: XmlEvent.StartElement, name: String): Double? =
        attribute(event, name)?.let { SvgValueParser.parseNumber(it, event.position) }

    private fun parseNonNegativeLength(event: XmlEvent.StartElement, name: String, required: Boolean): SvgLength? {
        val raw = attribute(event, name)
        if (raw == null) {
            if (required) svgFail("Element <${event.name.localName}> requires a '$name' attribute", event.position)
            return null
        }
        val length = SvgValueParser.parseLength(raw, event.position)
        return SvgValueParser.requireNonNegative(length, name, event.position)
    }

    private fun parseCommon(event: XmlEvent.StartElement): CommonProperties {
        val transform = attribute(event, "transform")?.let { SvgTransformParser.parse(it, event.position) } ?: SvgTransform.Identity
        return CommonProperties(attribute(event, "id"), transform, parseStyle(event))
    }

    private fun parseStyle(event: XmlEvent.StartElement): SvgStyle {
        val position = event.position
        val values = HashMap<String, String>()
        for (attribute in event.attributes) {
            if (attribute.isNamespaceDeclaration || attribute.name.prefix != null) continue
            val name = attribute.name.localName
            if (name in PRESENTATION_ATTRIBUTES) values[name] = attribute.value
        }
        val inline = attribute(event, "style")
        if (inline != null) {
            for (declaration in inline.split(';')) {
                val colon = declaration.indexOf(':')
                if (colon <= 0) continue
                val key = declaration.substring(0, colon).trim().lowercase()
                val value = declaration.substring(colon + 1).trim()
                if (key in PRESENTATION_ATTRIBUTES && value.isNotEmpty()) values[key] = value
            }
        }

        val strokeWidth = values["stroke-width"]?.takeIf { it.isNotBlank() }?.let { SvgValueParser.requireNonNegative(SvgValueParser.parseLength(it, position), "stroke-width", position) }
        val dashArray = values["stroke-dasharray"]?.takeIf { it.isNotBlank() }?.let { raw ->
            if (raw.trim().equals("none", ignoreCase = true)) null else SvgValueParser.parseLengthList(raw, position)
        }
        return SvgStyle(
            fill = styleToken(values, "fill"),
            fillOpacity = values["fill-opacity"]?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseOpacity(it, position) },
            fillRule = styleToken(values, "fill-rule"),
            stroke = styleToken(values, "stroke"),
            strokeOpacity = values["stroke-opacity"]?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseOpacity(it, position) },
            strokeWidth = strokeWidth,
            strokeLineCap = styleToken(values, "stroke-linecap"),
            strokeLineJoin = styleToken(values, "stroke-linejoin"),
            strokeMiterLimit = values["stroke-miterlimit"]?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseNumber(it, position) },
            strokeDashArray = dashArray,
            strokeDashOffset = values["stroke-dashoffset"]?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseLength(it, position) },
            opacity = values["opacity"]?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseOpacity(it, position) },
            color = styleToken(values, "color"),
            display = styleToken(values, "display"),
            visibility = styleToken(values, "visibility"),
            clipPath = styleToken(values, "clip-path"),
            clipRule = styleToken(values, "clip-rule"),
            mask = styleToken(values, "mask"),
            filter = styleToken(values, "filter"),
            markerStart = styleToken(values, "marker-start"),
            markerMid = styleToken(values, "marker-mid"),
            markerEnd = styleToken(values, "marker-end"),
            fontFamily = styleToken(values, "font-family"),
            fontSize = styleToken(values, "font-size"),
            fontStyle = styleToken(values, "font-style"),
            fontWeight = styleToken(values, "font-weight"),
            textAnchor = styleToken(values, "text-anchor"),
            textDecoration = styleToken(values, "text-decoration"),
            dominantBaseline = styleToken(values, "dominant-baseline"),
            letterSpacing = styleToken(values, "letter-spacing"),
            wordSpacing = styleToken(values, "word-spacing"),
            stopColor = styleToken(values, "stop-color"),
            stopOpacity = values["stop-opacity"]?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseOpacity(it, position) },
        )
    }

    private fun styleToken(values: Map<String, String>, name: String): String? = values[name]?.trim()?.takeIf { it.isNotEmpty() }

    private fun attribute(event: XmlEvent.StartElement, name: String): String? {
        for (attribute in event.attributes) {
            if (!attribute.isNamespaceDeclaration && attribute.name.prefix == null && attribute.name.localName == name) return attribute.value
        }
        return null
    }

    private fun attributeToken(event: XmlEvent.StartElement, name: String): String? = attribute(event, name)?.trim()?.takeIf { it.isNotEmpty() }

    private fun hrefAttribute(event: XmlEvent.StartElement): String? {
        for (attribute in event.attributes) {
            if (!attribute.isNamespaceDeclaration && attribute.name.localName == "href") return attribute.value
        }
        return null
    }

    private fun countElement(position: XmlPosition) {
        elementCount++
        if (elementCount > configuration.maxElements) svgFail("SVG exceeds the maximum element count of ${configuration.maxElements}", position)
    }

    private fun skipContent(event: XmlEvent.StartElement) {
        if (!event.empty) skipElementContent()
    }

    private fun skipElementContent() {
        var depth = 1
        while (depth > 0) {
            val event = reader.next() ?: svgFail("Unexpected end of SVG document", reader.position)
            when (event) {
                is XmlEvent.StartElement -> {
                    countElement(event.position)
                    if (!event.empty) depth++
                }
                is XmlEvent.EndElement -> depth--
                else -> Unit
            }
        }
    }

    private class CommonProperties(val id: String?, val transform: SvgTransform, val style: SvgStyle)
}

private fun isSvgNamespace(namespaceUri: String?): Boolean = namespaceUri == null || namespaceUri == "http://www.w3.org/2000/svg"

private val RAW_SKIPPED_ATTRIBUTES: Set<String> = ["id", "transform", "style"]

private val PRESENTATION_ATTRIBUTES: Set<String> = [
    "fill", "fill-opacity", "fill-rule",
    "stroke", "stroke-opacity", "stroke-width", "stroke-linecap", "stroke-linejoin", "stroke-miterlimit", "stroke-dasharray", "stroke-dashoffset",
    "opacity", "color",
    "display", "visibility", "clip-path", "clip-rule", "mask", "filter", "marker-start", "marker-mid", "marker-end",
    "font-family", "font-size", "font-style", "font-weight", "text-anchor", "text-decoration", "dominant-baseline", "letter-spacing", "word-spacing",
    "stop-color", "stop-opacity",
]
