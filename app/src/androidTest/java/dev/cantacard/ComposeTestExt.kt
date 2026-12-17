package dev.cantacard

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText

/** Vero se almeno un nodo mostra esattamente [text] (per `waitUntil`, senza eccezioni). */
fun ComposeTestRule.onAllNodesWithTextExists(text: String): Boolean =
    onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
