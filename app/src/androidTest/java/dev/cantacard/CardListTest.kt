package dev.cantacard

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** La lista si apre, mostra le tessere salvate e un tocco apre la tessera col suo numero. */
@RunWith(AndroidJUnit4::class)
class CardListTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val cards = TestCards()

    @Before
    fun setUp() = cards.firstInList()

    @After
    fun tearDown() = cards.clear()

    @Test
    fun listShowsCardsAndOpensOne() {
        // In cima alla lista anche sopra tessere vere (preferite "usate tra qualche ora"), così il
        // tocco non finisce sotto "Aggiungi" o fuori schermo.
        cards.add("Alfa di prova", "1234567890128", "EAN_13", favorite = true, lastUsed = TestCards.usedIn(2))
        cards.add("Beta di prova", "BETA-77", "CODE_128", favorite = true, lastUsed = TestCards.usedIn(1))
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists("Alfa di prova") }
            compose.onNodeWithText("Beta di prova").assertExists()
            compose.onNodeWithText("Beta di prova").performClick()
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists("BETA-77") }
        }
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
