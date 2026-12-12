package dev.cantacard.ui

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FestiveTest {

    @Test
    fun fromImmaculateConceptionToEpiphany() {
        assertTrue(Festive.isActive(LocalDate.of(2026, 12, 8)))
        assertTrue(Festive.isActive(LocalDate.of(2026, 12, 25)))
        assertTrue(Festive.isActive(LocalDate.of(2026, 12, 31)))
        assertTrue(Festive.isActive(LocalDate.of(2027, 1, 1)))
        assertTrue(Festive.isActive(LocalDate.of(2027, 1, 6)))
    }

    @Test
    fun restOfTheYear() {
        assertFalse(Festive.isActive(LocalDate.of(2026, 12, 7)))
        assertFalse(Festive.isActive(LocalDate.of(2027, 1, 7)))
        assertFalse(Festive.isActive(LocalDate.of(2026, 11, 30)))
        assertFalse(Festive.isActive(LocalDate.of(2026, 7, 15)))
        assertFalse(Festive.isActive(LocalDate.of(2027, 2, 1)))
    }
}
