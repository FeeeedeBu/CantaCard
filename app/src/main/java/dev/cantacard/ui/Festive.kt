package dev.cantacard.ui

import android.content.res.Resources
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.cantacard.R
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Grafica delle feste: dall'8 dicembre (Immacolata) al 6 gennaio (Epifania) il logo della lista ha
 * il cappello di Babbo Natale sulla faccia, sulla lista scende la neve ([Snowfall]) e tutte le
 * intestazioni hanno qualche fiocco fermo ([snowflakes]); le tessere della lista hanno un
 * cappello sull'angolo ([FestiveHats]). Per tutti, senza impostazioni
 * (scelte dell'utente del 12/12/2026); conta la data del telefono, niente rete. Dal 23/12/2026 (scelta
 * dell'utente) la neve scende anche nella schermata della tessera, ma **sempre dietro il codice**, che
 * ha il suo fondo bianco pieno con i margini: in cassa deve leggersi come prima. Mai in widget,
 * scorciatoie o icona dell'app.
 */
object Festive {
    fun isActive(date: LocalDate): Boolean = when (date.monthValue) {
        12 -> date.dayOfMonth >= 8
        1 -> date.dayOfMonth <= 6
        else -> false
    }
}

/** Letto una volta per schermata: chi la tiene aperta a cavallo del 6 gennaio la vede cambiare alla riapertura. */
@Composable
fun rememberFestive(): Boolean = remember { Festive.isActive(LocalDate.now()) }

/** Fiocchi di neve fermi dietro il contenuto (niente animazioni: nessun disegno continuo). */
fun Modifier.snowflakes(enabled: Boolean, color: Color = Color.White): Modifier =
    if (enabled) drawBehind { drawFlakes(color) } else this

/** Posizione in frazioni dell'intestazione, diametro in dp, opacità; `star` = fiocco a sei punte, altrimenti un puntino. */
private class Flake(val x: Float, val y: Float, val diameter: Float, val alpha: Float, val star: Boolean)

private val flakes = listOf(
    Flake(0.30f, 0.12f, 12f, 0.22f, true),
    Flake(0.46f, 0.30f, 6f, 0.28f, false),
    Flake(0.58f, 0.10f, 16f, 0.20f, true),
    Flake(0.70f, 0.36f, 8f, 0.24f, true),
    Flake(0.83f, 0.15f, 5f, 0.30f, false),
    Flake(0.93f, 0.42f, 14f, 0.18f, true),
    Flake(0.38f, 0.48f, 5f, 0.25f, false),
    Flake(0.10f, 0.78f, 10f, 0.18f, true),
    Flake(0.52f, 0.62f, 4f, 0.26f, false),
    Flake(0.97f, 0.08f, 6f, 0.26f, false),
    Flake(0.22f, 0.42f, 5f, 0.24f, false),
    Flake(0.78f, 0.70f, 11f, 0.18f, true),
    Flake(0.64f, 0.86f, 5f, 0.24f, false),
    Flake(0.04f, 0.30f, 6f, 0.24f, false),
)

private fun DrawScope.drawFlakes(tint: Color) {
    for (flake in flakes) {
        val center = Offset(flake.x * size.width, flake.y * size.height)
        val radius = flake.diameter.dp.toPx() / 2
        val color = tint.copy(alpha = flake.alpha)
        if (!flake.star) {
            drawCircle(color, radius, center)
            continue
        }
        drawStar(color, center, radius)
    }
}

/** Fiocco a sei punte. */
private fun DrawScope.drawStar(color: Color, center: Offset, radius: Float) {
    for (i in 0 until 3) {
        val angle = i * PI / 3 + PI / 2
        val arm = Offset((cos(angle) * radius).toFloat(), (sin(angle) * radius).toFloat())
        drawLine(color, center - arm, center + arm, strokeWidth = radius * 0.28f, cap = StrokeCap.Round)
    }
}

/** Un fiocco che scende: posizione di partenza in frazioni, velocità e oscillazione in dp. */
private class FallingFlake(
    val x: Float,
    val y: Float,
    val radius: Float,
    val speed: Float,
    val sway: Float,
    val swayPeriod: Float,
    val phase: Float,
    val alpha: Float,
)

/** Sempre gli stessi fiocchi (seme fisso): niente da ricordare tra un'apertura e l'altra. */
private val fallingFlakes = Random(2026).let { random ->
    List(64) {
        val size = random.nextFloat()
        FallingFlake(
            x = random.nextFloat(),
            y = random.nextFloat(),
            radius = 2.5f + size * 3.5f,
            // I fiocchi più grandi sono "più vicini" e scendono più in fretta.
            speed = 22f + size * 30f + random.nextFloat() * 8f,
            sway = 6f + random.nextFloat() * 14f,
            swayPeriod = 3f + random.nextFloat() * 4f,
            phase = random.nextFloat() * 2 * PI.toFloat(),
            alpha = 0.75f + size * 0.25f,
        )
    }
}

/**
 * Neve che scende, da mettere sopra la lista. Non ha gesti né semantica, quindi tocchi, scorrimento
 * e lettori di schermo arrivano alle tessere sotto come prima. Il tempo si legge solo nel disegno
 * (niente ricomposizioni) e si aggiorna circa 30 volte al secondo; si ferma da solo quando la lista
 * non è visibile. Con le animazioni tolte nelle impostazioni di Android i fiocchi restano fermi.
 * Ogni fiocco ha un bordo ([outline]) leggero per vedersi anche sullo sfondo chiaro. Con [onWhite]
 * (il foglio bianco della tessera) i fiocchi sono celesti e uno su tre è una stella.
 */
@Composable
fun Snowfall(
    modifier: Modifier = Modifier,
    outline: Color = Brand.Teal700,
    onWhite: Boolean = false,
) {
    val context = LocalContext.current
    val still = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val time = remember { mutableLongStateOf(0L) }
    if (!still) {
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (true) {
                withFrameNanos { now ->
                    if (now - start - time.longValue >= FRAME_NANOS) time.longValue = now - start
                }
            }
        }
    }
    Canvas(modifier) {
        val seconds = time.longValue / 1_000_000_000f
        val stroke = Stroke(width = 1.dp.toPx())
        fallingFlakes.forEachIndexed { i, flake ->
            val radius = flake.radius.dp.toPx()
            val span = size.height + 2 * radius
            val y = (flake.y * span + flake.speed.dp.toPx() * seconds) % span - radius
            val swing = sin(2 * PI.toFloat() * seconds / flake.swayPeriod + flake.phase)
            val x = flake.x * size.width + flake.sway.dp.toPx() * swing
            val center = Offset(x, y)
            when {
                onWhite && i % 3 == 0 -> drawStar(IceBlue.copy(alpha = flake.alpha), center, radius * 1.7f)
                onWhite -> drawCircle(IceBlue.copy(alpha = flake.alpha * 0.7f), radius, center)
                else -> {
                    drawCircle(Color.White.copy(alpha = flake.alpha), radius, center)
                    drawCircle(outline.copy(alpha = 0.3f), radius, center, style = stroke)
                }
            }
        }
    }
}

/** Neve sul foglio bianco della tessera: celeste chiaro, lontano dal nero delle barre. */
private val IceBlue = Color(0xFF9CCFEA)

/**
 * Davanti alla neve, dietro il codice o il numero: bianco pieno sotto il contenuto, che sfuma
 * tutto intorno, così i fiocchi svaniscono avvicinandosi invece di sparire di colpo. Serve solo
 * all'aspetto: il codice ha già il suo fondo bianco. Con [above] spento non sfuma verso l'alto (il
 * numero sta sotto il codice e non deve velarlo).
 */
fun Modifier.snowShield(enabled: Boolean, above: Boolean = true): Modifier = if (!enabled) this else drawBehind {
    val step = SHIELD_FADE.toPx() / SHIELD_STEPS
    for (i in SHIELD_STEPS downTo 0) {
        val out = i * step
        val top = if (above) out else 0f
        drawRoundRect(
            color = if (i == 0) Color.White else Color.White.copy(alpha = 0.3f),
            topLeft = Offset(-out, -top),
            size = Size(size.width + 2 * out, size.height + top + out),
            cornerRadius = CornerRadius(out),
        )
    }
}

private val SHIELD_FADE = 20.dp
private const val SHIELD_STEPS = 8

private const val FRAME_NANOS = 33_000_000L

/**
 * Cappelli sulle tessere della lista: sei cappelli cartoon diversi (disegno scelto dall'utente, ritagliato
 * in WebP con la trasparenza, ~53 KB in tutto), tutti con la stessa forma e allineati allo stesso modo rispetto
 * all'angolo della tessera, così si disegnano con le stesse misure. Letti una volta sola, alla prima
 * tessera del periodo delle feste.
 */
object FestiveHats {
    private val ids = intArrayOf(
        R.drawable.festive_hat_1,
        R.drawable.festive_hat_2,
        R.drawable.festive_hat_3,
        R.drawable.festive_hat_4,
        R.drawable.festive_hat_5,
        R.drawable.festive_hat_6,
    )

    @Volatile private var images: List<ImageBitmap>? = null

    fun load(resources: Resources): List<ImageBitmap> =
        images ?: ids.map { ImageBitmap.imageResource(resources, it) }.also { images = it }

    /** Cappello di una tessera: a caso, ma sempre lo stesso per la stessa tessera. */
    fun forCard(hats: List<ImageBitmap>, cardId: String): ImageBitmap = hats[Math.floorMod(cardId.hashCode(), hats.size)]

    /**
     * Larghezza del cappello rispetto alla tessera, con un massimo per le tessere grandi (tablet). Nel
     * disegno era metà tessera: sul telefono usciva dallo schermo e copriva la tessera accanto.
     */
    const val WIDTH = 0.32f
    val MAX_WIDTH = 60.dp

    /**
     * Quanto esce dall'angolo, in frazioni della larghezza del cappello (~16 dp su una tessera di 180 dp,
     * meno del margine laterale della griglia e dello spazio tra le tessere durante le feste).
     */
    const val LEFT = -0.27f
    const val TOP = -0.265f
}

/** Disegna [hat] a cavallo dell'angolo in alto a sinistra, fuori dal ritaglio della tessera. */
fun DrawScope.drawFestiveHat(hat: ImageBitmap) {
    val width = minOf(size.width * FestiveHats.WIDTH, FestiveHats.MAX_WIDTH.toPx())
    val height = width * hat.height / hat.width
    drawImage(
        image = hat,
        dstOffset = IntOffset((width * FestiveHats.LEFT).roundToInt(), (width * FestiveHats.TOP).roundToInt()),
        dstSize = IntSize(width.roundToInt(), height.roundToInt()),
        filterQuality = FilterQuality.Medium,
    )
}
