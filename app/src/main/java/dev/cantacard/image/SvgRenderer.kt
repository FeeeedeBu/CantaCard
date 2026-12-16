package dev.cantacard.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.cantacard.image.svg.Svg
import dev.cantacard.image.svg.SvgPath
import kotlin.math.ceil
import kotlin.math.max

/**
 * Disegna un logo SVG (solo quelli indicati dal catalogo, vedi [SiteIconFetcher]) in una bitmap,
 * con il lettore ridotto di [Svg]: nessuna libreria. Si usa solo al download dell'icona, mai
 * quando si mostra una tessera; ogni errore dà `null` (resta l'icona di prima).
 */
object SvgRenderer {

    /** Il logo si disegna con questo lato lungo, poi si riduce come le altre icone. */
    const val RENDER_SIDE = 1024

    /** Il testo sembra un SVG (o XML): si prova a leggerlo solo se non è un'immagine normale. */
    fun looksLikeSvg(bytes: ByteArray): Boolean {
        val head = bytes.copyOf(minOf(bytes.size, 1024)).decodeToString().trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return head.startsWith("<") && (head.contains("<svg") || head.startsWith("<?xml") || head.startsWith("<!"))
    }

    fun render(bytes: ByteArray, maxSide: Int = RENDER_SIDE): Bitmap? = try {
        if (bytes.size > Svg.MAX_CHARS) null else Svg.parse(bytes.decodeToString())?.let { draw(it, maxSide) }
    } catch (e: RuntimeException) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    private fun draw(svg: Svg, maxSide: Int): Bitmap? {
        val scale = maxSide / max(svg.width, svg.height)
        val w = ceil(svg.width * scale).toInt().coerceIn(1, maxSide)
        val h = ceil(svg.height * scale).toInt().coerceIn(1, maxSide)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        canvas.translate(-svg.minX, -svg.minY)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val path = Path()
        for (shape in svg.shapes) {
            path.rewind()
            toAndroid(shape.path, path)
            shape.fill?.let {
                path.fillType = if (shape.evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
                paint.style = Paint.Style.FILL
                paint.color = it
                canvas.drawPath(path, paint)
            }
            shape.stroke?.let {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = shape.strokeWidth
                paint.color = it
                canvas.drawPath(path, paint)
            }
        }
        return bitmap
    }

    private fun toAndroid(source: SvgPath, target: Path) {
        var k = 0
        for (i in 0 until source.opCount) {
            when (source.op(i)) {
                SvgPath.MOVE -> {
                    target.moveTo(source.coord(k), source.coord(k + 1))
                    k += 2
                }
                SvgPath.LINE -> {
                    target.lineTo(source.coord(k), source.coord(k + 1))
                    k += 2
                }
                SvgPath.CUBIC -> {
                    target.cubicTo(
                        source.coord(k), source.coord(k + 1),
                        source.coord(k + 2), source.coord(k + 3),
                        source.coord(k + 4), source.coord(k + 5),
                    )
                    k += 6
                }
                SvgPath.CLOSE -> target.close()
            }
        }
    }
}
