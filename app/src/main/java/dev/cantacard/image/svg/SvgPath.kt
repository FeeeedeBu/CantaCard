package dev.cantacard.image.svg

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Un tracciato ridotto a quattro comandi assoluti (sposta, linea, curva cubica, chiudi): archi,
 * curve quadratiche e forme semplici diventano curve cubiche, così si possono trasformare
 * (ruotare, inclinare) spostando solo i punti e Android li disegna con `Path` senza altro.
 */
internal class SvgPath {

    private var ops = ByteArray(64)
    private var coords = FloatArray(256)
    var opCount = 0
        private set
    var coordCount = 0
        private set

    fun op(index: Int): Byte = ops[index]
    fun coord(index: Int): Float = coords[index]

    fun moveTo(x: Float, y: Float) = add(MOVE, x, y)
    fun lineTo(x: Float, y: Float) = add(LINE, x, y)
    fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) = add(CUBIC, x1, y1, x2, y2, x, y)
    fun close() = add(CLOSE)

    private fun add(op: Byte, vararg values: Float) {
        if (opCount == ops.size) ops = ops.copyOf(ops.size * 2)
        while (coordCount + values.size > coords.size) coords = coords.copyOf(coords.size * 2)
        ops[opCount++] = op
        for (v in values) coords[coordCount++] = v
    }

    /** Applica la trasformazione a tutti i punti (esatta anche per le curve cubiche). */
    fun transform(m: SvgMatrix) {
        if (m.isIdentity) return
        var k = 0
        while (k < coordCount) {
            val x = coords[k]
            val y = coords[k + 1]
            coords[k] = m.x(x, y)
            coords[k + 1] = m.y(x, y)
            k += 2
        }
    }

    companion object {
        const val MOVE: Byte = 0
        const val LINE: Byte = 1
        const val CUBIC: Byte = 2
        const val CLOSE: Byte = 3

        /** Dimensione massima di un tracciato, per non spendere memoria su file fatti apposta. */
        const val MAX_COORDS = 400_000

        /** Legge l'attributo `d`; `null` se è scritto male prima ancora di disegnare qualcosa. */
        fun parse(data: String, into: SvgPath = SvgPath()): SvgPath? = PathDataReader(data, into).read()

        /** Rettangolo, con gli angoli arrotondati se [rx]/[ry] sono positivi. */
        fun rect(x: Float, y: Float, w: Float, h: Float, rxIn: Float, ryIn: Float, into: SvgPath = SvgPath()): SvgPath {
            var rx = rxIn
            var ry = ryIn
            if (rx <= 0f && ry > 0f) rx = ry
            if (ry <= 0f && rx > 0f) ry = rx
            rx = rx.coerceAtMost(w / 2f)
            ry = ry.coerceAtMost(h / 2f)
            if (rx <= 0f || ry <= 0f) {
                into.moveTo(x, y)
                into.lineTo(x + w, y)
                into.lineTo(x + w, y + h)
                into.lineTo(x, y + h)
                into.close()
                return into
            }
            val kx = rx * KAPPA
            val ky = ry * KAPPA
            into.moveTo(x + rx, y)
            into.lineTo(x + w - rx, y)
            into.cubicTo(x + w - rx + kx, y, x + w, y + ry - ky, x + w, y + ry)
            into.lineTo(x + w, y + h - ry)
            into.cubicTo(x + w, y + h - ry + ky, x + w - rx + kx, y + h, x + w - rx, y + h)
            into.lineTo(x + rx, y + h)
            into.cubicTo(x + rx - kx, y + h, x, y + h - ry + ky, x, y + h - ry)
            into.lineTo(x, y + ry)
            into.cubicTo(x, y + ry - ky, x + rx - kx, y, x + rx, y)
            into.close()
            return into
        }

        /** Ellisse (anche cerchio) di centro [cx], [cy] in quattro curve cubiche. */
        fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, into: SvgPath = SvgPath()): SvgPath {
            val kx = rx * KAPPA
            val ky = ry * KAPPA
            into.moveTo(cx + rx, cy)
            into.cubicTo(cx + rx, cy + ky, cx + kx, cy + ry, cx, cy + ry)
            into.cubicTo(cx - kx, cy + ry, cx - rx, cy + ky, cx - rx, cy)
            into.cubicTo(cx - rx, cy - ky, cx - kx, cy - ry, cx, cy - ry)
            into.cubicTo(cx + kx, cy - ry, cx + rx, cy - ky, cx + rx, cy)
            into.close()
            return into
        }

        /** `points` di `polygon`/`polyline`; [close] solo per il poligono. */
        fun polygon(points: String, close: Boolean, into: SvgPath = SvgPath()): SvgPath? {
            val numbers = NumberReader(points)
            val values = ArrayList<Float>()
            while (true) {
                numbers.skipSeparators()
                if (numbers.atEnd()) break
                values.add(numbers.number() ?: return null)
                if (values.size > MAX_COORDS) return null
            }
            if (values.size < 4) return null
            into.moveTo(values[0], values[1])
            var k = 2
            while (k + 1 < values.size) {
                into.lineTo(values[k], values[k + 1])
                k += 2
            }
            if (close) into.close()
            return into
        }

        /** Distanza dei punti di controllo per approssimare un quarto di cerchio con una cubica. */
        private const val KAPPA = 0.5522848f
    }
}

/** Matrice affine SVG: x' = a·x + c·y + e, y' = b·x + d·y + f. */
internal class SvgMatrix(
    val a: Float = 1f,
    val b: Float = 0f,
    val c: Float = 0f,
    val d: Float = 1f,
    val e: Float = 0f,
    val f: Float = 0f,
) {
    val isIdentity: Boolean get() = a == 1f && b == 0f && c == 0f && d == 1f && e == 0f && f == 0f

    fun x(x: Float, y: Float) = a * x + c * y + e
    fun y(x: Float, y: Float) = b * x + d * y + f

    /** Questa trasformazione seguita, all'interno, da [m] (come in `transform="A B"`). */
    fun times(m: SvgMatrix) = SvgMatrix(
        a * m.a + c * m.b,
        b * m.a + d * m.b,
        a * m.c + c * m.d,
        b * m.c + d * m.d,
        a * m.e + c * m.f + e,
        b * m.e + d * m.f + f,
    )

    /** Di quanto cambia in media una lunghezza (per lo spessore dei contorni). */
    val scale: Float get() = sqrt(abs(a * d - b * c))

    companion object {
        val IDENTITY = SvgMatrix()

        /** L'attributo `transform`; `null` se scritto male (allora il logo non si disegna). */
        fun parse(text: String): SvgMatrix? {
            var result = IDENTITY
            var i = 0
            while (true) {
                while (i < text.length && (text[i].isWhitespace() || text[i] == ',')) i++
                if (i >= text.length) return result
                val open = text.indexOf('(', i).takeIf { it >= 0 } ?: return null
                val close = text.indexOf(')', open).takeIf { it >= 0 } ?: return null
                val name = text.substring(i, open).trim()
                val numbers = NumberReader(text.substring(open + 1, close))
                val v = ArrayList<Float>()
                while (true) {
                    numbers.skipSeparators()
                    if (numbers.atEnd()) break
                    v.add(numbers.number() ?: return null)
                    if (v.size > 6) return null
                }
                val m = when (name) {
                    "matrix" -> if (v.size == 6) SvgMatrix(v[0], v[1], v[2], v[3], v[4], v[5]) else return null
                    "translate" -> when (v.size) {
                        1 -> SvgMatrix(e = v[0])
                        2 -> SvgMatrix(e = v[0], f = v[1])
                        else -> return null
                    }
                    "scale" -> when (v.size) {
                        1 -> SvgMatrix(a = v[0], d = v[0])
                        2 -> SvgMatrix(a = v[0], d = v[1])
                        else -> return null
                    }
                    "rotate" -> {
                        if (v.size != 1 && v.size != 3) return null
                        val r = Math.toRadians(v[0].toDouble())
                        val rot = SvgMatrix(cos(r).toFloat(), sin(r).toFloat(), -sin(r).toFloat(), cos(r).toFloat())
                        if (v.size == 1) {
                            rot
                        } else {
                            SvgMatrix(e = v[1], f = v[2]).times(rot).times(SvgMatrix(e = -v[1], f = -v[2]))
                        }
                    }
                    "skewX" -> if (v.size == 1) SvgMatrix(c = tan(Math.toRadians(v[0].toDouble())).toFloat()) else return null
                    "skewY" -> if (v.size == 1) SvgMatrix(b = tan(Math.toRadians(v[0].toDouble())).toFloat()) else return null
                    else -> return null
                }
                result = result.times(m)
                i = close + 1
            }
        }
    }
}

/** Legge numeri SVG: "1.5.5" sono due numeri, "-1-2" anche, con esponenti ("1e-3"). */
internal class NumberReader(private val s: String) {
    var pos = 0

    fun atEnd() = pos >= s.length

    fun skipSeparators() {
        while (pos < s.length && (s[pos].isWhitespace() || s[pos] == ',')) pos++
    }

    fun peek(): Char = s[pos]

    fun number(): Float? {
        val start = pos
        if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
        var digits = 0
        while (pos < s.length && s[pos].isDigit()) {
            pos++
            digits++
        }
        if (pos < s.length && s[pos] == '.') {
            pos++
            while (pos < s.length && s[pos].isDigit()) {
                pos++
                digits++
            }
        }
        if (digits == 0) {
            pos = start
            return null
        }
        if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
            val mark = pos
            pos++
            if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
            if (pos < s.length && s[pos].isDigit()) {
                while (pos < s.length && s[pos].isDigit()) pos++
            } else {
                pos = mark
            }
        }
        val value = s.substring(start, pos).toFloatOrNull() ?: return null
        return value.takeIf { it.isFinite() }
    }

    /** Un flag degli archi: una sola cifra 0 o 1, anche attaccata al numero dopo ("a1 1 0 01 5 5"). */
    fun flag(): Boolean? {
        skipSeparators()
        if (pos >= s.length) return null
        return when (s[pos]) {
            '0' -> { pos++; false }
            '1' -> { pos++; true }
            else -> null
        }
    }
}

/** Interpreta l'attributo `d` secondo le regole SVG; si ferma al primo errore tenendo il già letto. */
private class PathDataReader(data: String, private val path: SvgPath) {
    private val r = NumberReader(data)
    private var x = 0f
    private var y = 0f
    private var startX = 0f
    private var startY = 0f
    private var lastCtrlX = 0f
    private var lastCtrlY = 0f
    private var lastCmd = ' '
    private var hasMove = false

    fun read(): SvgPath? {
        var cmd = ' '
        while (true) {
            r.skipSeparators()
            if (r.atEnd()) break
            val c = r.peek()
            if (c.isLetter()) {
                cmd = c
                r.pos++
                if (cmd == 'Z' || cmd == 'z') {
                    closePath()
                    continue
                }
            } else if (cmd == ' ' || cmd == 'Z' || cmd == 'z') {
                return result()
            }
            if (!command(cmd)) return result()
            // Dopo uno "sposta", le coppie seguenti sono linee (regola SVG).
            if (cmd == 'M') cmd = 'L' else if (cmd == 'm') cmd = 'l'
            if (path.coordCount > SvgPath.MAX_COORDS) return null
        }
        return result()
    }

    private fun result(): SvgPath? = path.takeIf { hasMove }

    private fun n(): Float? {
        r.skipSeparators()
        return r.number()
    }

    private fun closePath() {
        if (!hasMove) return
        path.close()
        x = startX
        y = startY
        lastCmd = 'Z'
    }

    private fun command(cmd: Char): Boolean {
        val rel = cmd.isLowerCase()
        val ox = if (rel) x else 0f
        val oy = if (rel) y else 0f
        if (!hasMove && cmd != 'M' && cmd != 'm') return false
        when (cmd.uppercaseChar()) {
            'M' -> {
                val nx = (n() ?: return false) + ox
                val ny = (n() ?: return false) + oy
                path.moveTo(nx, ny)
                hasMove = true
                x = nx; y = ny; startX = nx; startY = ny
            }
            'L' -> {
                val nx = (n() ?: return false) + ox
                val ny = (n() ?: return false) + oy
                path.lineTo(nx, ny)
                x = nx; y = ny
            }
            'H' -> {
                x = (n() ?: return false) + ox
                path.lineTo(x, y)
            }
            'V' -> {
                y = (n() ?: return false) + oy
                path.lineTo(x, y)
            }
            'C' -> {
                val x1 = (n() ?: return false) + ox
                val y1 = (n() ?: return false) + oy
                val x2 = (n() ?: return false) + ox
                val y2 = (n() ?: return false) + oy
                val nx = (n() ?: return false) + ox
                val ny = (n() ?: return false) + oy
                cubic(x1, y1, x2, y2, nx, ny)
            }
            'S' -> {
                val reflect = lastCmd == 'C' || lastCmd == 'S'
                val x1 = if (reflect) 2 * x - lastCtrlX else x
                val y1 = if (reflect) 2 * y - lastCtrlY else y
                val x2 = (n() ?: return false) + ox
                val y2 = (n() ?: return false) + oy
                val nx = (n() ?: return false) + ox
                val ny = (n() ?: return false) + oy
                cubic(x1, y1, x2, y2, nx, ny)
                lastCmd = 'S'
                return true
            }
            'Q' -> {
                val qx = (n() ?: return false) + ox
                val qy = (n() ?: return false) + oy
                val nx = (n() ?: return false) + ox
                val ny = (n() ?: return false) + oy
                quad(qx, qy, nx, ny)
            }
            'T' -> {
                val reflect = lastCmd == 'Q' || lastCmd == 'T'
                val qx = if (reflect) 2 * x - lastCtrlX else x
                val qy = if (reflect) 2 * y - lastCtrlY else y
                val nx = (n() ?: return false) + ox
                val ny = (n() ?: return false) + oy
                quad(qx, qy, nx, ny)
                lastCmd = 'T'
                return true
            }
            'A' -> {
                val rx = abs(n() ?: return false)
                val ry = abs(n() ?: return false)
                val angle = n() ?: return false
                val large = r.flag() ?: return false
                val sweep = r.flag() ?: return false
                val nx = (n() ?: return false) + ox
                val ny = (n() ?: return false) + oy
                arc(rx, ry, angle, large, sweep, nx, ny)
                x = nx; y = ny
            }
            else -> return false
        }
        lastCmd = cmd.uppercaseChar()
        return true
    }

    private fun cubic(x1: Float, y1: Float, x2: Float, y2: Float, nx: Float, ny: Float) {
        path.cubicTo(x1, y1, x2, y2, nx, ny)
        lastCtrlX = x2; lastCtrlY = y2
        x = nx; y = ny
    }

    private fun quad(qx: Float, qy: Float, nx: Float, ny: Float) {
        // Una quadratica è una cubica con i controlli a 2/3 verso il punto di controllo.
        path.cubicTo(
            x + 2f / 3f * (qx - x), y + 2f / 3f * (qy - y),
            nx + 2f / 3f * (qx - nx), ny + 2f / 3f * (qy - ny),
            nx, ny,
        )
        lastCtrlX = qx; lastCtrlY = qy
        x = nx; y = ny
    }

    /** Arco ellittico (notazione dei punti estremi, SVG 1.1 appendice F.6) in curve cubiche. */
    private fun arc(rxIn: Float, ryIn: Float, angleDeg: Float, large: Boolean, sweep: Boolean, x2: Float, y2: Float) {
        val x1 = x
        val y1 = y
        if (x1 == x2 && y1 == y2) return
        if (rxIn == 0f || ryIn == 0f) {
            path.lineTo(x2, y2)
            return
        }
        var rx = rxIn.toDouble()
        var ry = ryIn.toDouble()
        val phi = Math.toRadians(angleDeg.toDouble())
        val cosPhi = cos(phi)
        val sinPhi = sin(phi)
        val dx = (x1 - x2) / 2.0
        val dy = (y1 - y2) / 2.0
        val x1p = cosPhi * dx + sinPhi * dy
        val y1p = -sinPhi * dx + cosPhi * dy
        val lambda = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry)
        if (lambda > 1) {
            val s = sqrt(lambda)
            rx *= s
            ry *= s
        }
        val num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p
        val den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
        var coef = if (den == 0.0) 0.0 else sqrt((num / den).coerceAtLeast(0.0))
        if (large == sweep) coef = -coef
        val cxp = coef * rx * y1p / ry
        val cyp = -coef * ry * x1p / rx
        val cx = cosPhi * cxp - sinPhi * cyp + (x1 + x2) / 2.0
        val cy = sinPhi * cxp + cosPhi * cyp + (y1 + y2) / 2.0
        val theta1 = atan2((y1p - cyp) / ry, (x1p - cxp) / rx)
        var delta = atan2((-y1p - cyp) / ry, (-x1p - cxp) / rx) - theta1
        if (sweep && delta < 0) delta += 2 * PI
        if (!sweep && delta > 0) delta -= 2 * PI
        // Al massimo un quarto di giro per curva cubica.
        val segments = ceil(abs(delta) / (PI / 2)).toInt().coerceIn(1, 4)
        val step = delta / segments
        val t = 4.0 / 3.0 * tan(step / 4)
        var theta = theta1
        for (k in 0 until segments) {
            val c1 = cos(theta)
            val s1 = sin(theta)
            val c2 = cos(theta + step)
            val s2 = sin(theta + step)
            val p1x = c1 - t * s1
            val p1y = s1 + t * c1
            val p2x = c2 + t * s2
            val p2y = s2 - t * c2
            fun px(ux: Double, uy: Double) = (cx + rx * cosPhi * ux - ry * sinPhi * uy).toFloat()
            fun py(ux: Double, uy: Double) = (cy + rx * sinPhi * ux + ry * cosPhi * uy).toFloat()
            val last = k == segments - 1
            path.cubicTo(
                px(p1x, p1y), py(p1x, p1y),
                px(p2x, p2y), py(p2x, p2y),
                if (last) x2 else px(c2, s2), if (last) y2 else py(c2, s2),
            )
            theta += step
        }
    }
}
