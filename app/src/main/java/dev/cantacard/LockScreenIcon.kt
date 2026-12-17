package dev.cantacard

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Icona «Tessere» tra le app (`activity-alias` di [LockedCardActivity] nel manifest): si può mettere
 * tra le scorciatoie della schermata di blocco (es. Samsung) e apre le tessere sopra il blocco,
 * senza sbloccare (scelta dell'utente del 17/12/2026). Esiste solo con "Tessere senza sbloccare"
 * acceso, così chi non usa la funzione non vede una seconda icona.
 */
object LockScreenIcon {

    private const val ALIAS = "dev.cantacard.LockedCardEntry"

    fun component(context: Context) = ComponentName(context.packageName, ALIAS)

    /** Accende o spegne l'icona; non fa niente se è già com'è (es. all'avvio dell'app). */
    fun setEnabled(context: Context, on: Boolean) {
        val pm = context.packageManager
        val wanted = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        if (pm.getComponentEnabledSetting(component(context)) == wanted) return
        pm.setComponentEnabledSetting(component(context), wanted, PackageManager.DONT_KILL_APP)
    }
}
