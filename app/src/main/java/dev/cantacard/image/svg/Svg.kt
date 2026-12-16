package dev.cantacard.image.svg

/**
 * Un logo SVG ridotto a forme piene e contorni, con le coordinate già trasformate nel sistema
 * del `viewBox`: si disegna con [dev.cantacard.image.SvgRenderer].
 *
 * Copre quello che usano i loghi dei siti dei negozi: `path`, `rect`, `circle`, `ellipse`,
 * `polygon`, `polyline`, `line`, gruppi, trasformazioni, colori pieni, opacità, `fill-rule`,
 * contorni semplici e i fogli di stile con regole per classe, id o elemento. Testo, immagini,
 * `use`, sfumature, maschere e filtri **non** sono supportati: un logo che li usa dà `null`
 * (resta l'icona di prima), mai un disegno sbagliato a metà. `clipPath` si ignora: nei loghi
 * esportati di solito ritaglia l'intera area.
 */
internal class Svg(
    val minX: Float,
    val minY: Float,
    val width: Float,
    val height: Float,
    val shapes: List<Shape>,
) {
    /** [fill] e [stroke] sono colori ARGB, `null` = nessuno. */
    class Shape(
        val path: SvgPath,
        val fill: Int?,
        val evenOdd: Boolean,
        val stroke: Int?,
        val strokeWidth: Float,
    )

    companion object {
        /** File più grandi si scartano senza leggerli. */
        const val MAX_CHARS = 512 * 1024
        const val MAX_SHAPES = 5_000

        fun parse(text: String): Svg? {
            if (text.length > MAX_CHARS) return null
            val root = SvgXml.parse(text) ?: return null
            if (root.name != "svg") return null
            return try {
                Builder(root).build()
            } catch (e: Unsupported) {
                null
            } catch (e: NumberFormatException) {
                null
            }
        }
    }

    private class Unsupported : RuntimeException()

    private class Style(
        val fill: Paint = Paint.Color(BLACK),
        val fillOpacity: Float = 1f,
        val stroke: Paint = Paint.None,
        val strokeOpacity: Float = 1f,
        val strokeWidth: Float = 1f,
        val opacity: Float = 1f,
        val evenOdd: Boolean = false,
        val color: Int = BLACK,
        val matrix: SvgMatrix = SvgMatrix.IDENTITY,
    )

    private sealed class Paint {
        object None : Paint()
        object Current : Paint()
        class Color(val argb: Int) : Paint()
    }

    private class Builder(private val root: SvgXml.Element) {
        private val rules = Css.parse(collectStyles(root))
        private val shapes = ArrayList<Shape>()
        private var coords = 0

        fun build(): Svg? {
            val box = viewBox() ?: return null
            walkChildren(root, inherit(Style(), root))
            return Svg(box[0], box[1], box[2], box[3], shapes).takeIf { shapes.isNotEmpty() }
        }

        private fun viewBox(): FloatArray? {
            root.attrs["viewBox"]?.let { text ->
                val v = numbers(text)
                if (v.size == 4 && v[2] > 0f && v[3] > 0f) return v.toFloatArray()
                return null
            }
            val w = length(root.attrs["width"]) ?: return null
            val h = length(root.attrs["height"]) ?: return null
            return if (w > 0f && h > 0f) floatArrayOf(0f, 0f, w, h) else null
        }

        private fun walkChildren(parent: SvgXml.Element, style: Style) {
            for (child in parent.children) walk(child, style)
        }

        private fun walk(element: SvgXml.Element, parentStyle: Style) {
            when (element.name) {
                // Non disegnano niente da sole.
                "defs", "clipPath", "style", "title", "desc", "metadata", "namedview", "symbol",
                "linearGradient", "radialGradient", "pattern", "marker", "script",
                -> return
                // Disegnerebbero qualcosa che qui non si sa disegnare: meglio nessun logo.
                "text", "image", "use", "foreignObject", "svg", "switch", "mask", "filter" -> throw Unsupported()
            }
            val props = properties(element)
            if (props["display"] == "none" || props["visibility"] == "hidden") return
            if (props["filter"].isSet() || props["mask"].isSet()) throw Unsupported()
            val style = inherit(parentStyle, element, props)
            when (element.name) {
                "g", "a" -> walkChildren(element, style)
                "path" -> element.attrs["d"]?.let { add(SvgPath.parse(it), style) }
                "rect" -> {
                    val w = length(element.attrs["width"]) ?: return
                    val h = length(element.attrs["height"]) ?: return
                    if (w <= 0f || h <= 0f) return
                    add(
                        SvgPath.rect(
                            length(element.attrs["x"]) ?: 0f, length(element.attrs["y"]) ?: 0f, w, h,
                            length(element.attrs["rx"]) ?: 0f, length(element.attrs["ry"]) ?: 0f,
                        ),
                        style,
                    )
                }
                "circle" -> {
                    val r = length(element.attrs["r"]) ?: return
                    if (r <= 0f) return
                    add(SvgPath.ellipse(length(element.attrs["cx"]) ?: 0f, length(element.attrs["cy"]) ?: 0f, r, r), style)
                }
                "ellipse" -> {
                    val rx = length(element.attrs["rx"]) ?: return
                    val ry = length(element.attrs["ry"]) ?: return
                    if (rx <= 0f || ry <= 0f) return
                    add(SvgPath.ellipse(length(element.attrs["cx"]) ?: 0f, length(element.attrs["cy"]) ?: 0f, rx, ry), style)
                }
                "polygon" -> element.attrs["points"]?.let { add(SvgPath.polygon(it, close = true), style) }
                "polyline" -> element.attrs["points"]?.let { add(SvgPath.polygon(it, close = false), style) }
                "line" -> {
                    val path = SvgPath()
                    path.moveTo(length(element.attrs["x1"]) ?: 0f, length(element.attrs["y1"]) ?: 0f)
                    path.lineTo(length(element.attrs["x2"]) ?: 0f, length(element.attrs["y2"]) ?: 0f)
                    // Una linea non ha area: si vede solo il contorno.
                    add(path, style, fillable = false)
                }
                // Elementi sconosciuti (di altri programmi): si saltano con il loro contenuto.
                else -> return
            }
        }

        private fun add(path: SvgPath?, style: Style, fillable: Boolean = true) {
            if (path == null) return
            coords += path.coordCount
            if (coords > SvgPath.MAX_COORDS || shapes.size >= MAX_SHAPES) throw Unsupported()
            val fill = if (fillable) color(style.fill, style, style.fillOpacity) else null
            val stroke = color(style.stroke, style, style.strokeOpacity)
            val strokeWidth = style.strokeWidth * style.matrix.scale
            if (fill == null && (stroke == null || strokeWidth <= 0f)) return
            path.transform(style.matrix)
            shapes.add(Shape(path, fill, style.evenOdd, stroke?.takeIf { strokeWidth > 0f }, strokeWidth))
        }

        private fun color(paint: Paint, style: Style, opacity: Float): Int? {
            val argb = when (paint) {
                Paint.None -> return null
                Paint.Current -> style.color
                is Paint.Color -> paint.argb
            }
            val alpha = ((argb ushr 24) * opacity * style.opacity).toInt().coerceIn(0, 255)
            if (alpha == 0) return null
            return (alpha shl 24) or (argb and 0xFFFFFF)
        }

        /** Le proprietà dell'elemento: attributi, poi regole del foglio di stile, poi `style=""`. */
        private fun properties(element: SvgXml.Element): Map<String, String> {
            val props = HashMap<String, String>()
            for (name in PROPERTIES) element.attrs[name]?.let { props[name] = it.trim() }
            props.putAll(rules.match(element.name, element.attrs["class"], element.attrs["id"]))
            element.attrs["style"]?.let { props.putAll(Css.declarations(it)) }
            return props
        }

        private fun inherit(parent: Style, element: SvgXml.Element, props: Map<String, String> = properties(element)): Style {
            val color = props["color"]?.let { parseColor(it, parent.color) } ?: parent.color
            fun paint(key: String, fallback: Paint): Paint {
                val value = props[key] ?: return fallback
                return when {
                    value == "none" || value == "transparent" -> Paint.None
                    value == "currentColor" || value == "currentcolor" -> Paint.Current
                    value == "inherit" -> fallback
                    value.startsWith("url(") -> throw Unsupported() // sfumature e motivi
                    else -> parseColor(value, color)?.let { Paint.Color(it) } ?: fallback
                }
            }
            val transform = element.attrs["transform"]?.let { SvgMatrix.parse(it) ?: throw Unsupported() }
            return Style(
                fill = paint("fill", parent.fill),
                fillOpacity = props["fill-opacity"]?.let(::opacity) ?: parent.fillOpacity,
                stroke = paint("stroke", parent.stroke),
                strokeOpacity = props["stroke-opacity"]?.let(::opacity) ?: parent.strokeOpacity,
                strokeWidth = props["stroke-width"]?.let(::length) ?: parent.strokeWidth,
                // L'opacità di un gruppo si applica a ogni forma (approssimazione: basta per i loghi).
                opacity = parent.opacity * (props["opacity"]?.let(::opacity) ?: 1f),
                evenOdd = props["fill-rule"]?.let { it == "evenodd" } ?: parent.evenOdd,
                color = color,
                matrix = if (transform == null) parent.matrix else parent.matrix.times(transform),
            )
        }

        private fun String?.isSet() = this != null && this != "none" && this.isNotBlank()
    }
}

private const val BLACK = 0xFF000000.toInt()

private val PROPERTIES = listOf(
    "fill", "fill-opacity", "fill-rule", "stroke", "stroke-opacity", "stroke-width",
    "opacity", "color", "display", "visibility", "filter", "mask",
)

private fun numbers(text: String): List<Float> {
    val r = NumberReader(text)
    val out = ArrayList<Float>()
    while (true) {
        r.skipSeparators()
        if (r.atEnd()) return out
        out.add(r.number() ?: return emptyList())
        if (out.size > 8) return emptyList()
    }
}

/** Una lunghezza come "12", "12.5px", "3e1"; le percentuali e le altre unità non valgono. */
private fun length(text: String?): Float? {
    val t = text?.trim()?.removeSuffix("px")?.trim() ?: return null
    val r = NumberReader(t)
    val value = r.number() ?: return null
    return value.takeIf { r.atEnd() }
}

private fun opacity(text: String): Float? {
    val t = text.trim()
    val value = if (t.endsWith("%")) length(t.dropLast(1))?.div(100f) else length(t)
    return value?.coerceIn(0f, 1f)
}

private fun collectStyles(element: SvgXml.Element, out: StringBuilder = StringBuilder()): String {
    if (element.name == "style") out.append(element.text).append('\n')
    for (child in element.children) collectStyles(child, out)
    return out.toString()
}

/** "#abc", "#aabbcc", "#aabbccdd", "rgb(…)", "rgba(…)" e i nomi di colore più comuni. */
private fun parseColor(text: String, current: Int): Int? {
    val t = text.trim().lowercase()
    if (t == "currentcolor") return current
    if (t.startsWith("#")) {
        val hex = t.substring(1)
        if (hex.any { Character.digit(it, 16) < 0 }) return null
        return when (hex.length) {
            3, 4 -> {
                val v = hex.map { Character.digit(it, 16) * 17 }
                val a = if (hex.length == 4) v[3] else 255
                (a shl 24) or (v[0] shl 16) or (v[1] shl 8) or v[2]
            }
            6 -> (0xFF shl 24) or hex.toInt(16)
            8 -> {
                val rgb = hex.substring(0, 6).toInt(16)
                val a = hex.substring(6).toInt(16)
                (a shl 24) or rgb
            }
            else -> null
        }
    }
    if (t.startsWith("rgb")) {
        val inside = t.substringAfter('(', "").substringBefore(')', "")
        val parts = inside.split(',', ' ', '/').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size != 3 && parts.size != 4) return null
        fun channel(p: String): Int? =
            if (p.endsWith("%")) length(p.dropLast(1))?.let { (it * 2.55f).toInt() } else length(p)?.toInt()
        val r = channel(parts[0])?.coerceIn(0, 255) ?: return null
        val g = channel(parts[1])?.coerceIn(0, 255) ?: return null
        val b = channel(parts[2])?.coerceIn(0, 255) ?: return null
        val a = if (parts.size == 4) ((opacity(parts[3]) ?: return null) * 255).toInt() else 255
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
    return NAMED[t]
}

private val NAMED = mapOf(
    "black" to 0xFF000000.toInt(), "white" to 0xFFFFFFFF.toInt(), "red" to 0xFFFF0000.toInt(),
    "green" to 0xFF008000.toInt(), "blue" to 0xFF0000FF.toInt(), "yellow" to 0xFFFFFF00.toInt(),
    "orange" to 0xFFFFA500.toInt(), "gray" to 0xFF808080.toInt(), "grey" to 0xFF808080.toInt(),
    "silver" to 0xFFC0C0C0.toInt(), "navy" to 0xFF000080.toInt(), "maroon" to 0xFF800000.toInt(),
    "purple" to 0xFF800080.toInt(), "teal" to 0xFF008080.toInt(), "lime" to 0xFF00FF00.toInt(),
    "aqua" to 0xFF00FFFF.toInt(), "cyan" to 0xFF00FFFF.toInt(), "fuchsia" to 0xFFFF00FF.toInt(),
    "magenta" to 0xFFFF00FF.toInt(), "olive" to 0xFF808000.toInt(),
)

/**
 * Fogli di stile ridotti: solo regole con selettori semplici (`.classe`, `#id`, `elemento`,
 * `elemento.classe`, anche separati da virgole). Il resto (discendenti, `:hover`, `@media`) si ignora.
 */
internal class Css private constructor(private val rules: List<Pair<Selector, Map<String, String>>>) {

    private class Selector(val tag: String?, val cls: String?, val id: String?) {
        val specificity = (if (id != null) 100 else 0) + (if (cls != null) 10 else 0) + (if (tag != null) 1 else 0)

        fun matches(name: String, classes: List<String>, id: String?): Boolean =
            (tag == null || tag == name) && (cls == null || cls in classes) && (this.id == null || this.id == id)
    }

    /** Le dichiarazioni che valgono per l'elemento, le più specifiche vincono (a pari, l'ultima). */
    fun match(name: String, classAttr: String?, id: String?): Map<String, String> {
        if (rules.isEmpty()) return emptyMap()
        val classes = classAttr?.split(' ', '\t', '\n')?.filter { it.isNotEmpty() }.orEmpty()
        val out = HashMap<String, String>()
        rules.withIndex()
            .filter { it.value.first.matches(name, classes, id) }
            .sortedWith(compareBy({ it.value.first.specificity }, { it.index }))
            .forEach { out.putAll(it.value.second) }
        return out
    }

    companion object {
        private const val MAX_RULES = 2_000
        private val SIMPLE = Regex("([a-zA-Z][\\w-]*)?(?:\\.([\\w-]+))?(?:#([\\w-]+))?")

        fun parse(text: String): Css {
            val css = text.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            val rules = ArrayList<Pair<Selector, Map<String, String>>>()
            var i = 0
            while (i < css.length && rules.size < MAX_RULES) {
                val open = css.indexOf('{', i)
                if (open < 0) break
                val close = css.indexOf('}', open)
                if (close < 0) break
                val selectors = css.substring(i, open).trim()
                if (selectors.startsWith("@")) {
                    // @media e simili: si salta il blocco intero (con le parentesi annidate).
                    var depth = 0
                    var j = open
                    while (j < css.length) {
                        if (css[j] == '{') depth++
                        if (css[j] == '}' && --depth == 0) break
                        j++
                    }
                    i = j + 1
                    continue
                }
                val declarations = declarations(css.substring(open + 1, close))
                for (s in selectors.split(',')) {
                    val m = SIMPLE.matchEntire(s.trim()) ?: continue
                    val (tag, cls, id) = m.destructured
                    if (tag.isEmpty() && cls.isEmpty() && id.isEmpty()) continue
                    rules.add(Selector(tag.ifEmpty { null }, cls.ifEmpty { null }, id.ifEmpty { null }) to declarations)
                }
                i = close + 1
            }
            return Css(rules)
        }

        /** "fill: #fff; opacity: .5" → mappa; `!important` si ignora. */
        fun declarations(text: String): Map<String, String> {
            val out = HashMap<String, String>()
            for (part in text.split(';')) {
                val colon = part.indexOf(':')
                if (colon <= 0) continue
                val key = part.substring(0, colon).trim().lowercase()
                val value = part.substring(colon + 1).replace("!important", "").trim()
                if (key.isNotEmpty() && value.isNotEmpty()) out[key] = value
            }
            return out
        }
    }
}
