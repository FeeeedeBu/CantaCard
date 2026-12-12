package dev.cantacard.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Grafica delle feste: dall'8 dicembre (Immacolata) al 6 gennaio (Epifania) il logo della lista ha
 * il cappello di Babbo Natale e le intestazioni verdi qualche fiocco di neve. Per tutti, senza
 * impostazioni (scelta dell'utente del 12/12/2026); conta la data del telefono, niente rete. Mai
 * nella schermata della tessera, in widget, scorciatoie o icona dell'app.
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
fun Modifier.snowflakes(enabled: Boolean): Modifier = if (enabled) drawBehind { drawFlakes() } else this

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

private fun DrawScope.drawFlakes() {
    for (flake in flakes) {
        val center = Offset(flake.x * size.width, flake.y * size.height)
        val radius = flake.diameter.dp.toPx() / 2
        val color = Color.White.copy(alpha = flake.alpha)
        if (!flake.star) {
            drawCircle(color, radius, center)
            continue
        }
        for (i in 0 until 3) {
            val angle = i * PI / 3 + PI / 2
            val arm = Offset((cos(angle) * radius).toFloat(), (sin(angle) * radius).toFloat())
            drawLine(color, center - arm, center + arm, strokeWidth = radius * 0.28f, cap = StrokeCap.Round)
        }
    }
}
