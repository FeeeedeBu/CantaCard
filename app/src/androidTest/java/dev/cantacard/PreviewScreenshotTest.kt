package dev.cantacard

import android.graphics.Bitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Provvisorio: cattura scelta del negozio e impostazioni per un'anteprima (non va su main). */
@RunWith(AndroidJUnit4::class)
class PreviewScreenshotTest {
    @Test
    fun capture() {
        val app: CantaCardApp = ApplicationProvider.getApplicationContext()
        fun shot(name: String) {
            Thread.sleep(2500)
            val b: Bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            File(app.filesDir, name).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        ActivityScenario.launch(StorePickerActivity::class.java).use { shot("store.png") }
        ActivityScenario.launch(SettingsActivity::class.java).use { shot("settings.png") }
    }
}
