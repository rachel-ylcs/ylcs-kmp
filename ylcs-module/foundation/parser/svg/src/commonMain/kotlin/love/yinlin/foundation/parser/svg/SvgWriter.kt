package love.yinlin.foundation.parser.svg

internal class SvgWriter {
    fun write(document: SvgDocument): String = buildString {
        append("<svg xmlns=\"http://www.w3.org/2000/svg\"")
        document.viewBox?.let { appendViewBox(this, it) }
        document.width?.let { appendAttribute(this, "width", formatSvgLength(it)) }
        document.height?.let { appendAttribute(this, "height", formatSvgLength(it)) }
        document.preserveAspectRatio?.let { appendAttribute(this, "preserveAspectRatio", it) }
        appendCommon(this, document.root)

        if (document.root.children.isEmpty()) append("/>")
        else {
            append('>')
            for (child in document.root.children) {
                append('\n')
                writeElement(child, this, 1)
            }
            append('\n')
            append("</svg>")
        }
    }

    private fun writeElement(element: SvgElement, builder: StringBuilder, depth: Int) {
        repeat(depth) { builder.append("  ") }
        when (element) {
            is SvgGroup -> {
                builder.append("<g")
                appendCommon(builder, element)
                appendChildren(builder, "g", element.children, depth)
            }
            is SvgNestedSvg -> {
                builder.append("<svg")
                appendAttribute(builder, "x", formatSvgLength(element.x))
                appendAttribute(builder, "y", formatSvgLength(element.y))
                element.width?.let { appendAttribute(builder, "width", formatSvgLength(it)) }
                element.height?.let { appendAttribute(builder, "height", formatSvgLength(it)) }
                element.viewBox?.let { appendViewBox(builder, it) }
                element.preserveAspectRatio?.let { appendAttribute(builder, "preserveAspectRatio", it) }
                appendCommon(builder, element)
                appendChildren(builder, "svg", element.children, depth)
            }
            is SvgDefs -> {
                builder.append("<defs")
                appendCommon(builder, element)
                appendChildren(builder, "defs", element.children, depth)
            }
            is SvgSymbol -> {
                builder.append("<symbol")
                element.width?.let { appendAttribute(builder, "width", formatSvgLength(it)) }
                element.height?.let { appendAttribute(builder, "height", formatSvgLength(it)) }
                element.viewBox?.let { appendViewBox(builder, it) }
                element.preserveAspectRatio?.let { appendAttribute(builder, "preserveAspectRatio", it) }
                element.refX?.let { appendAttribute(builder, "refX", formatSvgNumber(it)) }
                element.refY?.let { appendAttribute(builder, "refY", formatSvgNumber(it)) }
                appendCommon(builder, element)
                appendChildren(builder, "symbol", element.children, depth)
            }
            is SvgAnchor -> {
                builder.append("<a")
                element.href?.let { appendAttribute(builder, "href", it) }
                element.target?.let { appendAttribute(builder, "target", it) }
                element.download?.let { appendAttribute(builder, "download", it) }
                appendCommon(builder, element)
                appendChildren(builder, "a", element.children, depth)
            }
            is SvgSwitch -> {
                builder.append("<switch")
                appendCommon(builder, element)
                appendChildren(builder, "switch", element.children, depth)
            }
            is SvgTitle -> {
                builder.append("<title")
                appendPlainTextElement(builder, "title", element.text)
            }
            is SvgDesc -> {
                builder.append("<desc")
                appendPlainTextElement(builder, "desc", element.text)
            }
            is SvgMetadata -> {
                builder.append("<metadata")
                appendPlainTextElement(builder, "metadata", element.text)
            }
            is SvgText -> {
                builder.append("<text")
                appendLengthList(builder, "x", element.x)
                appendLengthList(builder, "y", element.y)
                appendLengthList(builder, "dx", element.dx)
                appendLengthList(builder, "dy", element.dy)
                appendNumberList(builder, "rotate", element.rotate)
                element.textLength?.let { appendAttribute(builder, "textLength", formatSvgLength(it)) }
                element.lengthAdjust?.let { appendAttribute(builder, "lengthAdjust", it) }
                appendCommon(builder, element)
                if (element.content.isEmpty()) builder.append("/>")
                else {
                    builder.append('>')
                    appendTextContents(builder, element.content)
                    builder.append("</text>")
                }
            }
            is SvgImage -> {
                builder.append("<image")
                appendAttribute(builder, "href", element.href)
                appendAttribute(builder, "x", formatSvgLength(element.x))
                appendAttribute(builder, "y", formatSvgLength(element.y))
                element.width?.let { appendAttribute(builder, "width", formatSvgLength(it)) }
                element.height?.let { appendAttribute(builder, "height", formatSvgLength(it)) }
                element.preserveAspectRatio?.let { appendAttribute(builder, "preserveAspectRatio", it) }
                element.crossOrigin?.let { appendAttribute(builder, "crossorigin", it) }
                appendCommon(builder, element)
                builder.append("/>")
            }
            is SvgUse -> {
                builder.append("<use")
                appendAttribute(builder, "href", element.href)
                appendAttribute(builder, "x", formatSvgLength(element.x))
                appendAttribute(builder, "y", formatSvgLength(element.y))
                element.width?.let { appendAttribute(builder, "width", formatSvgLength(it)) }
                element.height?.let { appendAttribute(builder, "height", formatSvgLength(it)) }
                appendCommon(builder, element)
                builder.append("/>")
            }
            is SvgLinearGradient -> {
                builder.append("<linearGradient")
                element.x1?.let { appendAttribute(builder, "x1", formatSvgLength(it)) }
                element.y1?.let { appendAttribute(builder, "y1", formatSvgLength(it)) }
                element.x2?.let { appendAttribute(builder, "x2", formatSvgLength(it)) }
                element.y2?.let { appendAttribute(builder, "y2", formatSvgLength(it)) }
                element.gradientUnits?.let { appendAttribute(builder, "gradientUnits", it) }
                if (!element.gradientTransform.isIdentity) appendAttribute(builder, "gradientTransform", formatSvgTransform(element.gradientTransform))
                element.spreadMethod?.let { appendAttribute(builder, "spreadMethod", it) }
                element.href?.let { appendAttribute(builder, "href", it) }
                appendCommon(builder, element)
                appendChildren(builder, "linearGradient", element.children, depth)
            }
            is SvgRadialGradient -> {
                builder.append("<radialGradient")
                element.cx?.let { appendAttribute(builder, "cx", formatSvgLength(it)) }
                element.cy?.let { appendAttribute(builder, "cy", formatSvgLength(it)) }
                element.r?.let { appendAttribute(builder, "r", formatSvgLength(it)) }
                element.fx?.let { appendAttribute(builder, "fx", formatSvgLength(it)) }
                element.fy?.let { appendAttribute(builder, "fy", formatSvgLength(it)) }
                element.fr?.let { appendAttribute(builder, "fr", formatSvgLength(it)) }
                element.gradientUnits?.let { appendAttribute(builder, "gradientUnits", it) }
                if (!element.gradientTransform.isIdentity) appendAttribute(builder, "gradientTransform", formatSvgTransform(element.gradientTransform))
                element.spreadMethod?.let { appendAttribute(builder, "spreadMethod", it) }
                element.href?.let { appendAttribute(builder, "href", it) }
                appendCommon(builder, element)
                appendChildren(builder, "radialGradient", element.children, depth)
            }
            is SvgGradientStop -> {
                builder.append("<stop")
                appendAttribute(builder, "offset", formatSvgNumber(element.offset))
                appendCommon(builder, element)
                builder.append("/>")
            }
            is SvgClipPath -> {
                builder.append("<clipPath")
                element.clipPathUnits?.let { appendAttribute(builder, "clipPathUnits", it) }
                appendCommon(builder, element)
                appendChildren(builder, "clipPath", element.children, depth)
            }
            is SvgMask -> {
                builder.append("<mask")
                element.x?.let { appendAttribute(builder, "x", formatSvgLength(it)) }
                element.y?.let { appendAttribute(builder, "y", formatSvgLength(it)) }
                element.width?.let { appendAttribute(builder, "width", formatSvgLength(it)) }
                element.height?.let { appendAttribute(builder, "height", formatSvgLength(it)) }
                element.maskUnits?.let { appendAttribute(builder, "maskUnits", it) }
                element.maskContentUnits?.let { appendAttribute(builder, "maskContentUnits", it) }
                appendCommon(builder, element)
                appendChildren(builder, "mask", element.children, depth)
            }
            is SvgPattern -> {
                builder.append("<pattern")
                element.x?.let { appendAttribute(builder, "x", formatSvgLength(it)) }
                element.y?.let { appendAttribute(builder, "y", formatSvgLength(it)) }
                element.width?.let { appendAttribute(builder, "width", formatSvgLength(it)) }
                element.height?.let { appendAttribute(builder, "height", formatSvgLength(it)) }
                element.patternUnits?.let { appendAttribute(builder, "patternUnits", it) }
                element.patternContentUnits?.let { appendAttribute(builder, "patternContentUnits", it) }
                if (!element.patternTransform.isIdentity) appendAttribute(builder, "patternTransform", formatSvgTransform(element.patternTransform))
                element.viewBox?.let { appendViewBox(builder, it) }
                element.preserveAspectRatio?.let { appendAttribute(builder, "preserveAspectRatio", it) }
                element.href?.let { appendAttribute(builder, "href", it) }
                appendCommon(builder, element)
                appendChildren(builder, "pattern", element.children, depth)
            }
            is SvgMarker -> {
                builder.append("<marker")
                element.markerWidth?.let { appendAttribute(builder, "markerWidth", formatSvgLength(it)) }
                element.markerHeight?.let { appendAttribute(builder, "markerHeight", formatSvgLength(it)) }
                element.refX?.let { appendAttribute(builder, "refX", formatSvgNumber(it)) }
                element.refY?.let { appendAttribute(builder, "refY", formatSvgNumber(it)) }
                element.orient?.let { appendAttribute(builder, "orient", it) }
                element.markerUnits?.let { appendAttribute(builder, "markerUnits", it) }
                element.viewBox?.let { appendViewBox(builder, it) }
                element.preserveAspectRatio?.let { appendAttribute(builder, "preserveAspectRatio", it) }
                appendCommon(builder, element)
                appendChildren(builder, "marker", element.children, depth)
            }
            is SvgFilter -> {
                builder.append("<filter")
                element.x?.let { appendAttribute(builder, "x", formatSvgLength(it)) }
                element.y?.let { appendAttribute(builder, "y", formatSvgLength(it)) }
                element.width?.let { appendAttribute(builder, "width", formatSvgLength(it)) }
                element.height?.let { appendAttribute(builder, "height", formatSvgLength(it)) }
                element.filterUnits?.let { appendAttribute(builder, "filterUnits", it) }
                element.primitiveUnits?.let { appendAttribute(builder, "primitiveUnits", it) }
                element.href?.let { appendAttribute(builder, "href", it) }
                appendCommon(builder, element)
                appendChildren(builder, "filter", element.children, depth)
            }
            is SvgRawElement -> {
                builder.append('<').append(element.name)
                for ((name, value) in element.attributes) appendAttribute(builder, name, value)
                appendCommon(builder, element)
                if (element.children.isEmpty() && element.text == null) builder.append("/>")
                else {
                    builder.append('>')
                    element.text?.let { appendEscapedText(builder, it) }
                    for (child in element.children) writeElement(child, builder, 0)
                    builder.append("</").append(element.name).append('>')
                }
            }
            is SvgPath -> {
                builder.append("<path")
                appendAttribute(builder, "d", formatPath(element.commands))
                appendCommon(builder, element)
                builder.append("/>")
            }
            is SvgRect -> {
                builder.append("<rect")
                appendAttribute(builder, "x", formatSvgLength(element.x))
                appendAttribute(builder, "y", formatSvgLength(element.y))
                appendAttribute(builder, "width", formatSvgLength(element.width))
                appendAttribute(builder, "height", formatSvgLength(element.height))
                element.rx?.let { appendAttribute(builder, "rx", formatSvgLength(it)) }
                element.ry?.let { appendAttribute(builder, "ry", formatSvgLength(it)) }
                appendCommon(builder, element)
                builder.append("/>")
            }
            is SvgCircle -> {
                builder.append("<circle")
                appendAttribute(builder, "cx", formatSvgLength(element.cx))
                appendAttribute(builder, "cy", formatSvgLength(element.cy))
                appendAttribute(builder, "r", formatSvgLength(element.r))
                appendCommon(builder, element)
                builder.append("/>")
            }
            is SvgEllipse -> {
                builder.append("<ellipse")
                appendAttribute(builder, "cx", formatSvgLength(element.cx))
                appendAttribute(builder, "cy", formatSvgLength(element.cy))
                appendAttribute(builder, "rx", formatSvgLength(element.rx))
                appendAttribute(builder, "ry", formatSvgLength(element.ry))
                appendCommon(builder, element)
                builder.append("/>")
            }
            is SvgLine -> {
                builder.append("<line")
                appendAttribute(builder, "x1", formatSvgLength(element.x1))
                appendAttribute(builder, "y1", formatSvgLength(element.y1))
                appendAttribute(builder, "x2", formatSvgLength(element.x2))
                appendAttribute(builder, "y2", formatSvgLength(element.y2))
                appendCommon(builder, element)
                builder.append("/>")
            }
            is SvgPolyline -> {
                builder.append("<polyline")
                appendAttribute(builder, "points", formatPoints(element.points))
                appendCommon(builder, element)
                builder.append("/>")
            }
            is SvgPolygon -> {
                builder.append("<polygon")
                appendAttribute(builder, "points", formatPoints(element.points))
                appendCommon(builder, element)
                builder.append("/>")
            }
        }
    }

    private fun appendChildren(builder: StringBuilder, tag: String, children: List<SvgElement>, depth: Int) {
        if (children.isEmpty()) {
            builder.append("/>")
            return
        }
        builder.append('>')
        for (child in children) {
            builder.append('\n')
            writeElement(child, builder, depth + 1)
        }
        builder.append('\n')
        repeat(depth) { builder.append("  ") }
        builder.append("</").append(tag).append('>')
    }

    private fun appendPlainTextElement(builder: StringBuilder, tag: String, text: String) {
        if (text.isEmpty()) builder.append("/>")
        else {
            builder.append('>')
            appendEscapedText(builder, text)
            builder.append("</").append(tag).append('>')
        }
    }

    private fun appendTextContents(builder: StringBuilder, contents: List<SvgTextContent>) {
        for (content in contents) {
            when (content) {
                is SvgTextLiteral -> appendEscapedText(builder, content.text)
                is SvgTextSpan -> {
                    builder.append("<tspan")
                    appendLengthList(builder, "x", content.x)
                    appendLengthList(builder, "y", content.y)
                    appendLengthList(builder, "dx", content.dx)
                    appendLengthList(builder, "dy", content.dy)
                    appendNumberList(builder, "rotate", content.rotate)
                    content.textLength?.let { appendAttribute(builder, "textLength", formatSvgLength(it)) }
                    content.lengthAdjust?.let { appendAttribute(builder, "lengthAdjust", it) }
                    content.id?.let { appendAttribute(builder, "id", it) }
                    appendStyle(builder, content.style)
                    if (content.content.isEmpty()) builder.append("/>")
                    else {
                        builder.append('>')
                        appendTextContents(builder, content.content)
                        builder.append("</tspan>")
                    }
                }
                is SvgTextPath -> {
                    builder.append("<textPath")
                    appendAttribute(builder, "href", content.href)
                    content.startOffset?.let { appendAttribute(builder, "startOffset", formatSvgLength(it)) }
                    content.method?.let { appendAttribute(builder, "method", it) }
                    content.spacing?.let { appendAttribute(builder, "spacing", it) }
                    content.side?.let { appendAttribute(builder, "side", it) }
                    content.id?.let { appendAttribute(builder, "id", it) }
                    appendStyle(builder, content.style)
                    if (content.content.isEmpty()) builder.append("/>")
                    else {
                        builder.append('>')
                        appendTextContents(builder, content.content)
                        builder.append("</textPath>")
                    }
                }
            }
        }
    }

    private fun appendCommon(builder: StringBuilder, element: SvgElement) {
        element.id?.let { appendAttribute(builder, "id", it) }
        if (!element.transform.isIdentity) appendAttribute(builder, "transform", formatSvgTransform(element.transform))
        appendStyle(builder, element.style)
    }

    private fun appendStyle(builder: StringBuilder, style: SvgStyle) {
        style.fill?.let { appendAttribute(builder, "fill", it) }
        style.fillOpacity?.let { appendAttribute(builder, "fill-opacity", formatSvgNumber(it)) }
        style.fillRule?.let { appendAttribute(builder, "fill-rule", it) }
        style.stroke?.let { appendAttribute(builder, "stroke", it) }
        style.strokeOpacity?.let { appendAttribute(builder, "stroke-opacity", formatSvgNumber(it)) }
        style.strokeWidth?.let { appendAttribute(builder, "stroke-width", formatSvgLength(it)) }
        style.strokeLineCap?.let { appendAttribute(builder, "stroke-linecap", it) }
        style.strokeLineJoin?.let { appendAttribute(builder, "stroke-linejoin", it) }
        style.strokeMiterLimit?.let { appendAttribute(builder, "stroke-miterlimit", formatSvgNumber(it)) }
        style.strokeDashArray?.let { array -> appendAttribute(builder, "stroke-dasharray", array.joinToString(" ") { formatSvgLength(it) }) }
        style.strokeDashOffset?.let { appendAttribute(builder, "stroke-dashoffset", formatSvgLength(it)) }
        style.opacity?.let { appendAttribute(builder, "opacity", formatSvgNumber(it)) }
        style.color?.let { appendAttribute(builder, "color", it) }
        style.display?.let { appendAttribute(builder, "display", it) }
        style.visibility?.let { appendAttribute(builder, "visibility", it) }
        style.clipPath?.let { appendAttribute(builder, "clip-path", it) }
        style.clipRule?.let { appendAttribute(builder, "clip-rule", it) }
        style.mask?.let { appendAttribute(builder, "mask", it) }
        style.filter?.let { appendAttribute(builder, "filter", it) }
        style.markerStart?.let { appendAttribute(builder, "marker-start", it) }
        style.markerMid?.let { appendAttribute(builder, "marker-mid", it) }
        style.markerEnd?.let { appendAttribute(builder, "marker-end", it) }
        style.fontFamily?.let { appendAttribute(builder, "font-family", it) }
        style.fontSize?.let { appendAttribute(builder, "font-size", it) }
        style.fontStyle?.let { appendAttribute(builder, "font-style", it) }
        style.fontWeight?.let { appendAttribute(builder, "font-weight", it) }
        style.textAnchor?.let { appendAttribute(builder, "text-anchor", it) }
        style.textDecoration?.let { appendAttribute(builder, "text-decoration", it) }
        style.dominantBaseline?.let { appendAttribute(builder, "dominant-baseline", it) }
        style.letterSpacing?.let { appendAttribute(builder, "letter-spacing", it) }
        style.wordSpacing?.let { appendAttribute(builder, "word-spacing", it) }
        style.stopColor?.let { appendAttribute(builder, "stop-color", it) }
        style.stopOpacity?.let { appendAttribute(builder, "stop-opacity", formatSvgNumber(it)) }
    }

    private fun appendViewBox(builder: StringBuilder, viewBox: SvgViewBox) {
        appendAttribute(builder, "viewBox", "${formatSvgNumber(viewBox.minX)} ${formatSvgNumber(viewBox.minY)} ${formatSvgNumber(viewBox.width)} ${formatSvgNumber(viewBox.height)}")
    }

    private fun appendLengthList(builder: StringBuilder, name: String, values: List<SvgLength>) {
        if (values.isEmpty()) return
        appendAttribute(builder, name, values.joinToString(" ") { formatSvgLength(it) })
    }

    private fun appendNumberList(builder: StringBuilder, name: String, values: List<Double>) {
        if (values.isEmpty()) return
        appendAttribute(builder, name, values.joinToString(" ") { formatSvgNumber(it) })
    }

    private fun appendAttribute(builder: StringBuilder, name: String, value: String) {
        builder.append(' ').append(name).append("=\"")
        appendEscaped(builder, value)
        builder.append('"')
    }

    private fun appendEscaped(builder: StringBuilder, value: String) {
        for (c in value) {
            when (c) {
                '&' -> builder.append("&amp;")
                '<' -> builder.append("&lt;")
                '>' -> builder.append("&gt;")
                '"' -> builder.append("&quot;")
                else -> builder.append(c)
            }
        }
    }

    private fun appendEscapedText(builder: StringBuilder, value: String) {
        for (c in value) {
            when (c) {
                '&' -> builder.append("&amp;")
                '<' -> builder.append("&lt;")
                '>' -> builder.append("&gt;")
                else -> builder.append(c)
            }
        }
    }

    private fun formatSvgLength(length: SvgLength): String = "${formatSvgNumber(length.value)}${length.unit.symbol}"

    private fun formatPoints(points: List<SvgPoint>): String = points.joinToString(" ") { "${formatSvgNumber(it.x)} ${formatSvgNumber(it.y)}" }

    private fun formatPath(commands: List<SvgPathCommand>): String = buildString {
        for (command in commands) {
            if (isNotEmpty()) append(' ')
            when (command) {
                is SvgPathCommand.MoveTo -> append(if (command.relative) 'm' else 'M').append(' ').append(formatSvgNumber(command.x)).append(' ').append(formatSvgNumber(command.y))
                is SvgPathCommand.LineTo -> append(if (command.relative) 'l' else 'L').append(' ').append(formatSvgNumber(command.x)).append(' ').append(formatSvgNumber(command.y))
                is SvgPathCommand.HorizontalTo -> append(if (command.relative) 'h' else 'H').append(' ').append(formatSvgNumber(command.x))
                is SvgPathCommand.VerticalTo -> append(if (command.relative) 'v' else 'V').append(' ').append(formatSvgNumber(command.y))
                is SvgPathCommand.CurveTo -> append(if (command.relative) 'c' else 'C').append(' ').append(formatSvgNumber(command.x1)).append(' ').append(formatSvgNumber(command.y1)).append(' ').append(formatSvgNumber(command.x2)).append(' ').append(formatSvgNumber(command.y2)).append(' ').append(formatSvgNumber(command.x)).append(' ').append(formatSvgNumber(command.y))
                is SvgPathCommand.SmoothCurveTo -> append(if (command.relative) 's' else 'S').append(' ').append(formatSvgNumber(command.x2)).append(' ').append(formatSvgNumber(command.y2)).append(' ').append(formatSvgNumber(command.x)).append(' ').append(formatSvgNumber(command.y))
                is SvgPathCommand.QuadraticTo -> append(if (command.relative) 'q' else 'Q').append(' ').append(formatSvgNumber(command.x1)).append(' ').append(formatSvgNumber(command.y1)).append(' ').append(formatSvgNumber(command.x)).append(' ').append(formatSvgNumber(command.y))
                is SvgPathCommand.SmoothQuadraticTo -> append(if (command.relative) 't' else 'T').append(' ').append(formatSvgNumber(command.x)).append(' ').append(formatSvgNumber(command.y))
                is SvgPathCommand.ArcTo -> append(if (command.relative) 'a' else 'A').append(' ').append(formatSvgNumber(command.rx)).append(' ').append(formatSvgNumber(command.ry)).append(' ').append(formatSvgNumber(command.xAxisRotation)).append(' ').append(if (command.largeArc) '1' else '0').append(' ').append(if (command.sweep) '1' else '0').append(' ').append(formatSvgNumber(command.x)).append(' ').append(formatSvgNumber(command.y))
                SvgPathCommand.ClosePath -> append('Z')
            }
        }
    }
}

internal fun formatSvgTransform(transform: SvgTransform): String = transform.operations.joinToString(" ") { operation ->
    when (operation) {
        is SvgTransformOperation.Matrix -> "matrix(${formatSvgNumber(operation.a)} ${formatSvgNumber(operation.b)} ${formatSvgNumber(operation.c)} ${formatSvgNumber(operation.d)} ${formatSvgNumber(operation.e)} ${formatSvgNumber(operation.f)})"
        is SvgTransformOperation.Translate -> "translate(${formatSvgNumber(operation.x)} ${formatSvgNumber(operation.y)})"
        is SvgTransformOperation.Scale -> "scale(${formatSvgNumber(operation.x)} ${formatSvgNumber(operation.y)})"
        is SvgTransformOperation.Rotate -> if (operation.centerX == 0.0 && operation.centerY == 0.0) {
            "rotate(${formatSvgNumber(operation.angle)})"
        } else {
            "rotate(${formatSvgNumber(operation.angle)} ${formatSvgNumber(operation.centerX)} ${formatSvgNumber(operation.centerY)})"
        }
        is SvgTransformOperation.SkewX -> "skewX(${formatSvgNumber(operation.angle)})"
        is SvgTransformOperation.SkewY -> "skewY(${formatSvgNumber(operation.angle)})"
    }
}
