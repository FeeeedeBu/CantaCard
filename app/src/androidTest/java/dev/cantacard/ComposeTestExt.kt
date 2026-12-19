package dev.cantacard

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import dev.cantacard.barcode.BarcodeDecoder
import dev.cantacard.barcode.ScannedCode

/** Vero se almeno un nodo mostra esattamente [text] (per `waitUntil`, senza eccezioni). */
fun ComposeTestRule.onAllNodesWithTextExists(text: String): Boolean =
    onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

/** Codice letto con ZXing dall'immagine dello schermo, come farebbe il lettore della cassa. */
fun ComposeTestRule.readCodeOnScreen(): ScannedCode? {
    waitForIdle()
    val screen: Bitmap = onRoot().captureToImage().asAndroidBitmap()
    val pixels = IntArray(screen.width * screen.height)
    screen.getPixels(pixels, 0, screen.width, 0, 0, screen.width, screen.height)
    return BarcodeDecoder.decodeImage(pixels, screen.width, screen.height)
}
