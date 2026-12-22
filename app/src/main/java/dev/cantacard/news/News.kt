package dev.cantacard.news

import androidx.annotation.ArrayRes
import dev.cantacard.R

/** Una versione nella pagina "Novità": i punti sono un `string-array` (italiano e inglese). */
data class NewsEntry(
    val versionCode: Int,
    val versionName: String,
    /** Data di uscita, ISO `yyyy-MM-dd`. */
    val date: String,
    @ArrayRes val items: Int,
)

/**
 * Novità dell'app, scritte nell'APK (nessuna rete). Non compaiono mai da sole: dopo un aggiornamento
 * c'è solo un pallino sul menu ⋮ della lista e sulla riga "Novità" delle impostazioni, finché non
 * si apre la pagina. Mai nulla nella schermata della tessera, nei widget o nelle scorciatoie.
 *
 * **A ogni versione con qualcosa da raccontare**: aggiungere la voce in cima a [entries] (con la
 * data di uscita) e il suo `string-array` in `values/` e `values-en/`. Ogni punto è
 * "Titolo: descrizione" (il titolo si mostra in grassetto).
 */
object News {

    val entries: List<NewsEntry> = listOf(
        NewsEntry(33, "0.5.0", "2026-12-22", R.array.news_0_5_0),
        NewsEntry(32, "0.4.21", "2026-12-20", R.array.news_0_4_21),
        NewsEntry(31, "0.4.20", "2026-12-19", R.array.news_0_4_20),
        NewsEntry(30, "0.4.19", "2026-12-18", R.array.news_0_4_19),
        NewsEntry(29, "0.4.18", "2026-12-17", R.array.news_0_4_18),
        NewsEntry(28, "0.4.17", "2026-12-17", R.array.news_0_4_17),
        NewsEntry(27, "0.4.16", "2026-12-17", R.array.news_0_4_16),
        NewsEntry(26, "0.4.15", "2026-12-17", R.array.news_0_4_15),
        NewsEntry(25, "0.4.14", "2026-12-16", R.array.news_0_4_14),
        NewsEntry(24, "0.4.13", "2026-12-14", R.array.news_0_4_13),
        NewsEntry(23, "0.4.12", "2026-12-13", R.array.news_0_4_12),
        NewsEntry(22, "0.4.11", "2026-12-12", R.array.news_0_4_11),
        NewsEntry(21, "0.4.10", "2026-12-12", R.array.news_0_4_10),
        NewsEntry(20, "0.4.9", "2026-12-11", R.array.news_0_4_9),
        NewsEntry(19, "0.4.8", "2026-12-10", R.array.news_0_4_8),
        NewsEntry(18, "0.4.7", "2026-12-10", R.array.news_0_4_7),
        NewsEntry(17, "0.4.6", "2026-12-09", R.array.news_0_4_6),
        NewsEntry(16, "0.4.5", "2026-12-09", R.array.news_0_4_5),
        NewsEntry(15, "0.4.4", "2026-12-08", R.array.news_0_4_4),
        NewsEntry(14, "0.4.3", "2026-12-08", R.array.news_0_4_3),
        NewsEntry(13, "0.4.2", "2026-12-08", R.array.news_0_4_2),
        NewsEntry(12, "0.4.1", "2026-12-08", R.array.news_0_4_1),
        NewsEntry(11, "0.4.0", "2026-12-07", R.array.news_0_4_0),
    )

    /** Versione dell'ultima voce. */
    val latest: Int get() = entries.first().versionCode

    /** "Condividi" è nuova dalla 0.4.7 (versionCode 18). */
    const val SHARE_SINCE = 18

    /** Per quante versioni dopo la sua uscita una funzione resta "Nuovo" (se non la si usa prima). */
    private const val BADGE_VERSIONS = 2

    /**
     * Ultima voce già vista alla prima apertura di questa versione dell'app: chi installa da zero
     * non ha niente di "nuovo" ([latest]); chi aggiorna da una versione senza Novità sì (0).
     */
    fun initialSeen(freshInstall: Boolean): Int = if (freshInstall) latest else 0

    fun hasUnseen(seen: Int): Boolean = seen < latest

    /** Etichetta "Nuovo" accanto a una funzione uscita in [since]: finché non la si usa, per due versioni. */
    fun badgeVisible(since: Int, currentVersion: Int, used: Boolean): Boolean =
        !used && currentVersion < since + BADGE_VERSIONS
}
