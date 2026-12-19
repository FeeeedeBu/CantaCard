package dev.cantacard

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry

/** Comando della shell del telefono (con i permessi della shell), aspettando che finisca. */
fun shell(command: String): String =
    ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command),
    ).use { it.readBytes().decodeToString() }
