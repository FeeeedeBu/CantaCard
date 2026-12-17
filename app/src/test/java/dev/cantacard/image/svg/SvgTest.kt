package dev.cantacard.image.svg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Lettore SVG dei loghi. Solo disegni di prova scritti qui (forme e colori qualsiasi): mai loghi
 * veri dei negozi nel repository.
 */
class SvgTest {

    private fun svg(body: String, attrs: String = """viewBox="0 0 100 50"""") =
        """<svg xmlns="http://www.w3.org/2000/svg" $attrs>$body</svg>"""

    /** I punti di un tracciato come coppie (x, y), per controllarli. */
    private fun points(path: SvgPath): List<Pair<Float, Float>> =
        (0 until path.coordCount step 2).map { path.coord(it) to path.coord(it + 1) }

    private fun assertNear(expected: Float, actual: Float, delta: Float = 0.01f) = assertEquals(expected, actual, delta)

    @Test
    fun simpleShapesWithViewBox() {
        val image = Svg.parse(svg("""<rect x="10" y="5" width="20" height="10" fill="#ff0000"/><circle cx="70" cy="25" r="10" fill="#00f"/>"""))!!
        assertEquals(0f, image.minX)
        assertEquals(100f, image.width)
        assertEquals(50f, image.height)
        assertEquals(2, image.shapes.size)
        assertEquals(0xFFFF0000.toInt(), image.shapes[0].fill)
        assertEquals(0xFF0000FF.toInt(), image.shapes[1].fill)
        assertEquals(listOf(10f to 5f, 30f to 5f, 30f to 15f, 10f to 15f), points(image.shapes[0].path))
    }

    @Test
    fun sizeFromWidthAndHeightWithoutViewBox() {
        val image = Svg.parse(svg("<path d='M0 0H10V10Z'/>", """width="212px" height="26""""))!!
        assertEquals(212f, image.width)
        assertEquals(26f, image.height)
        // Nero se non è indicato nessun colore.
        assertEquals(0xFF000000.toInt(), image.shapes[0].fill)
    }

    @Test
    fun pathDataRelativeImplicitAndShortForms() {
        val path = SvgPath.parse("m10 10 5 0 0 5h-5v-5zM1.5.5L-1-2l1e1,0")!!
        val ops = (0 until path.opCount).map { path.op(it) }
        assertEquals(
            listOf(SvgPath.MOVE, SvgPath.LINE, SvgPath.LINE, SvgPath.LINE, SvgPath.LINE, SvgPath.CLOSE, SvgPath.MOVE, SvgPath.LINE, SvgPath.LINE),
            ops,
        )
        assertEquals(
            listOf(10f to 10f, 15f to 10f, 15f to 15f, 10f to 15f, 10f to 10f, 1.5f to 0.5f, -1f to -2f, 9f to -2f),
            points(path),
        )
    }

    @Test
    fun smoothAndQuadraticCurvesBecomeCubics() {
        val path = SvgPath.parse("M0 0C0 10 10 10 10 0S20-10 20 0Q25 10 30 0T40 0")!!
        assertTrue((0 until path.opCount).drop(1).all { path.op(it) == SvgPath.CUBIC })
        val p = points(path)
        // "S" riflette il secondo controllo della curva prima: (10,10) attorno a (10,0) → (10,-10).
        assertEquals(10f to -10f, p[4])
        assertEquals(20f to 0f, p[6])
        assertEquals(40f to 0f, p.last())
    }

    @Test
    fun arcsEndWhereTheyShouldAndStayOnTheCircle() {
        // Mezzo cerchio di raggio 10 da (0,10) a (20,10), centro (10,10), anche con i flag attaccati.
        for (d in listOf("M0 10A10 10 0 0 1 20 10", "M0 10a10,10 0 0120,0")) {
            val path = SvgPath.parse(d)!!
            val p = points(path)
            assertEquals(20f to 10f, p.last())
            // Gli estremi di ogni curva stanno sul cerchio.
            for (k in 3 until p.size step 3) assertNear(10f, hypot(p[k].first - 10f, p[k].second - 10f), 0.01f)
        }
        // Raggi troppo piccoli si allargano quanto basta (regola SVG), senza errori.
        assertNotNull(SvgPath.parse("M0 0A1 1 0 1 1 50 0"))
    }

    @Test
    fun badPathDataKeepsWhatWasRead() {
        assertNull(SvgPath.parse("L10 10"))
        assertNull(SvgPath.parse("hello"))
        val partial = SvgPath.parse("M0 0L10 10L20 x")!!
        assertEquals(2, partial.opCount)
    }

    @Test
    fun transformsAreAppliedToThePoints() {
        val image = Svg.parse(
            svg(
                """<g transform="translate(10,20) scale(2)"><rect width="5" height="5" transform="rotate(90)"/></g>""",
            ),
        )!!
        val p = points(image.shapes[0].path)
        // rotate(90): (5,0) → (0,5); poi scale 2 e translate (10,20) → (10,30).
        assertNear(10f, p[1].first)
        assertNear(30f, p[1].second)
        val m = SvgMatrix.parse("rotate(180 5 5)")!!
        assertNear(10f, m.x(0f, 0f))
        assertNear(10f, m.y(0f, 0f))
        assertNull(SvgMatrix.parse("rotate(1,2)"))
        assertNull(SvgMatrix.parse("perspective(3)"))
    }

    @Test
    fun styleSheetClassesIdsAndInlineStyle() {
        val image = Svg.parse(
            svg(
                """
                <defs><style type="text/css"><![CDATA[
                  /* commento */
                  .a, .b { fill: #00ff00 }
                  #special { fill: #0000ff }
                  rect { fill: #ff0000 }
                  @media print { .a { fill: #ffffff } }
                  g .a:hover { fill: #ffffff }
                ]]></style></defs>
                <rect class="a" width="1" height="1"/>
                <rect class="a" id="special" width="1" height="1"/>
                <rect class="a" style="fill:#123456 !important" width="1" height="1"/>
                <rect width="1" height="1"/>
                <path class="b" fill="#ffffff" d="M0 0h1v1z"/>
                """.trimIndent(),
            ),
        )!!
        assertEquals(
            listOf(0xFF00FF00, 0xFF0000FF, 0xFF123456, 0xFFFF0000, 0xFF00FF00).map { it.toInt() },
            image.shapes.map { it.fill },
        )
    }

    @Test
    fun inheritanceCurrentColorOpacityAndFillRule() {
        val image = Svg.parse(
            svg(
                """
                <g fill="currentColor" color="#336699" opacity="0.5" fill-rule="evenodd">
                  <path d="M0 0h10v10z"/>
                  <path fill="rgb(255, 0, 0)" fill-opacity=".5" fill-rule="nonzero" d="M0 0h10v10z"/>
                </g>
                """.trimIndent(),
            ),
        )!!
        // Opacità del gruppo 0,5: alfa 127.
        assertEquals(127, image.shapes[0].fill!! ushr 24)
        assertEquals(0x336699, image.shapes[0].fill!! and 0xFFFFFF)
        assertTrue(image.shapes[0].evenOdd)
        assertEquals(0xFF0000, image.shapes[1].fill!! and 0xFFFFFF)
        assertEquals(63, image.shapes[1].fill!! ushr 24)
        assertFalse(image.shapes[1].evenOdd)
    }

    @Test
    fun strokesAndHiddenOrNonDrawingElements() {
        val image = Svg.parse(
            svg(
                """
                <title>prova</title>
                <clipPath id="c"><rect width="100" height="50"/></clipPath>
                <g clip-path="url(#c)">
                  <line x1="0" y1="0" x2="10" y2="0" stroke="#000" stroke-width="4"/>
                  <rect width="5" height="5" display="none"/>
                  <g style="display:none"><rect width="5" height="5"/></g>
                  <rect width="5" height="5" fill="none"/>
                  <polygon points="0,0 10,0 5,8"/>
                </g>
                <sodipodi:namedview pagecolor="#ffffff"/>
                """.trimIndent(),
            ),
        )!!
        assertEquals(2, image.shapes.size)
        assertNull(image.shapes[0].fill)
        assertEquals(4f, image.shapes[0].strokeWidth)
        assertNotNull(image.shapes[1].fill)
    }

    @Test
    fun unsupportedFeaturesGiveNoLogo() {
        for (body in listOf(
            "<text x='0' y='10'>Nome</text><rect width='1' height='1'/>",
            "<image href='x.png' width='1' height='1'/>",
            "<use href='#a'/>",
            "<linearGradient id='g'/><rect fill='url(#g)' width='1' height='1'/>",
            "<rect mask='url(#m)' width='1' height='1'/>",
            "<svg viewBox='0 0 1 1'><rect width='1' height='1'/></svg>",
            "<rect transform='rotate(' width='1' height='1'/>",
        )) {
            assertNull(body, Svg.parse(svg(body)))
        }
    }

    @Test
    fun notAnSvgOrNothingToDraw() {
        assertNull(Svg.parse(""))
        assertNull(Svg.parse("<html><body>404</body></html>"))
        assertNull(Svg.parse("<svg viewBox='0 0 10 10'></svg>"))
        assertNull(Svg.parse("<svg><rect width='1' height='1'/></svg>"))
        assertNull(Svg.parse("<svg viewBox='0 0 0 10'><rect width='1' height='1'/></svg>"))
        assertNull(Svg.parse("\u0000\u0001 binario"))
    }

    @Test
    fun declarationsAndEntitiesAreNeverExpanded() {
        // Un DOCTYPE con entità annidate ("billion laughs"): si salta senza espandere niente.
        val laughs = buildString {
            append("<?xml version='1.0'?><!DOCTYPE svg [<!ENTITY a0 'ha'>")
            for (k in 1..9) append("<!ENTITY a$k '&a${k - 1};&a${k - 1};&a${k - 1};&a${k - 1};&a${k - 1};&a${k - 1};&a${k - 1};&a${k - 1};&a${k - 1};&a${k - 1};'>")
            append("<!ENTITY ext SYSTEM 'file:///etc/passwd'>]>")
            append("<!-- commento --><svg viewBox='0 0 10 10'><title>&a9;&ext;</title><rect width='10' height='10' fill='#a&amp;b'/></svg>")
        }
        val image = Svg.parse(laughs)!!
        assertEquals(1, image.shapes.size)
        assertEquals("a&b <x> é", SvgXml.decode("a&amp;b &lt;x&gt; &#233;"))
        assertEquals("&a9;", SvgXml.decode("&a9;"))
    }

    @Test
    fun limitsStopOversizedFiles() {
        val deep = "<g>".repeat(SvgXml.MAX_DEPTH + 5) + "<rect width='1' height='1'/>" + "</g>".repeat(SvgXml.MAX_DEPTH + 5)
        assertNull(Svg.parse(svg(deep)))
        val many = "<rect width='1' height='1'/>".repeat(SvgXml.MAX_ELEMENTS + 1)
        assertNull(Svg.parse(svg(many)))
        assertNull(Svg.parse(svg("<rect width='1' height='1'/>" + " ".repeat(Svg.MAX_CHARS))))
        val longPath = "M0 0" + " L1 1".repeat(SvgPath.MAX_COORDS)
        assertNull(SvgPath.parse(longPath))
    }

    @Test
    fun brokenFilesNeverThrow() {
        val sample = svg(
            """
            <defs><style>.x{fill:#0a0}</style></defs>
            <g transform="matrix(1 0 0 1 2 3)" fill="#123"><path class="x" d="M0 0c1 2 3 4 5 6s7 8 9 0a5 5 0 1 0 10 10q1 1 2 2t3 3z"/></g>
            <rect x="1" y="1" width="8" height="8" rx="2"/><ellipse cx="5" cy="5" rx="2" ry="3"/>
            <polyline points="0 0 1 1 2 0" stroke="red" fill="none"/>
            """.trimIndent(),
        )
        assertNotNull(Svg.parse(sample))
        // Ogni troncamento del file (come un download interrotto) e caratteri a caso: mai eccezioni.
        for (end in sample.indices) Svg.parse(sample.substring(0, end))
        val random = Random(42)
        val alphabet = "<>/=\"' svgpathdMLCAZz0123456789.-#,;:{}()!&[]?"
        repeat(2_000) {
            val text = buildString { repeat(random.nextInt(1, 200)) { append(alphabet[random.nextInt(alphabet.length)]) } }
            Svg.parse("<svg viewBox='0 0 10 10'>$text")
            SvgPath.parse(text)
            SvgMatrix.parse(text)
        }
    }
}
