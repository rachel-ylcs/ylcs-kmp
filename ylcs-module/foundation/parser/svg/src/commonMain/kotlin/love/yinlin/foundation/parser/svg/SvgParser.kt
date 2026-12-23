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
        val position = event.position
        val viewBox = attribute(event, "viewBox")?.let { SvgValueParser.parseViewBox(it, position) }
        val width = attribute(event, "width")?.let { SvgValueParser.requireNonNegative(SvgValueParser.parseLength(it, position), "width", position) }
        val height = attribute(event, "height")?.let { SvgValueParser.requireNonNegative(SvgValueParser.parseLength(it, position), "height", position) }
        val preserveAspectRatio = attribute(event, "preserveAspectRatio")?.trim()?.takeIf { it.isNotEmpty() }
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
            "g", "svg" -> {
                val common = parseCommon(event)
                val children = if (event.empty) [] else readChildren()
                SvgGroup(children, common.id, common.transform, common.style)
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
            else -> {
                skipContent(event)
                null
            }
        }
    }

    private fun parseLengthAttribute(event: XmlEvent.StartElement, name: String): SvgLength? =
        attribute(event, name)?.let { SvgValueParser.parseLength(it, event.position) }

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
            fill = values["fill"]?.trim()?.takeIf { it.isNotEmpty() },
            fillOpacity = values["fill-opacity"]?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseOpacity(it, position) },
            fillRule = values["fill-rule"]?.trim()?.takeIf { it.isNotEmpty() },
            stroke = values["stroke"]?.trim()?.takeIf { it.isNotEmpty() },
            strokeOpacity = values["stroke-opacity"]?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseOpacity(it, position) },
            strokeWidth = strokeWidth,
            strokeLineCap = values["stroke-linecap"]?.trim()?.takeIf { it.isNotEmpty() },
            strokeLineJoin = values["stroke-linejoin"]?.trim()?.takeIf { it.isNotEmpty() },
            strokeMiterLimit = values["stroke-miterlimit"]?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseNumber(it, position) },
            strokeDashArray = dashArray,
            strokeDashOffset = values["stroke-dashoffset"]?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseLength(it, position) },
            opacity = values["opacity"]?.takeIf { it.isNotBlank() }?.let { SvgValueParser.parseOpacity(it, position) },
            color = values["color"]?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    private fun attribute(event: XmlEvent.StartElement, name: String): String? {
        for (attribute in event.attributes) {
            if (!attribute.isNamespaceDeclaration && attribute.name.prefix == null && attribute.name.localName == name) return attribute.value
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

private val PRESENTATION_ATTRIBUTES: Set<String> = [
    "fill", "fill-opacity", "fill-rule",
    "stroke", "stroke-opacity", "stroke-width", "stroke-linecap", "stroke-linejoin", "stroke-miterlimit", "stroke-dasharray", "stroke-dashoffset",
    "opacity", "color",
]
