package love.yinlin.foundation.parser.svg

internal class SvgWriter {
    fun write(document: SvgDocument): String = buildString {
        append("<svg xmlns=\"http://www.w3.org/2000/svg\"")
        document.viewBox?.let {
            appendAttribute(this, "viewBox", "${formatSvgNumber(it.minX)} ${formatSvgNumber(it.minY)} ${formatSvgNumber(it.width)} ${formatSvgNumber(it.height)}")
        }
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
                if (element.children.isEmpty()) builder.append("/>")
                else {
                    builder.append('>')
                    for (child in element.children) {
                        builder.append('\n')
                        writeElement(child, builder, depth + 1)
                    }
                    builder.append('\n')
                    repeat(depth) { builder.append("  ") }
                    builder.append("</g>")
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
