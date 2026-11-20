package com.ben.kolcalendar.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards the hard accessibility requirement: every text/background pair is >= 7:1 (WCAG AAA). */
class ContrastTest {

    private val usedPairs = listOf(
        "yellow on black" to (KolColors.Yellow to KolColors.Black),
        "white on black" to (KolColors.White to KolColors.Black),
        "black on yellow (main button)" to (KolColors.Black to KolColors.Yellow),
        "black on white (main button)" to (KolColors.Black to KolColors.White),
        "black on blue (new reminder)" to (KolColors.Black to KolColors.Blue),
        "black on green (yes)" to (KolColors.Black to KolColors.Green),
        "black on red (no / cancel)" to (KolColors.Black to KolColors.Red),
        "black on orange (alarm)" to (KolColors.Black to KolColors.Orange),
        "blue on black (new-reminder title)" to (KolColors.Blue to KolColors.Black),
        "orange on black (alarm text)" to (KolColors.Orange to KolColors.Black),
    )

    @Test
    fun allUsedPairsMeetAAA() {
        usedPairs.forEach { (name, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("$name is only %.2f:1".format(ratio), ratio >= 7.0)
        }
    }

    @Test
    fun knownValues() {
        assertEquals(21.0, contrastRatio(KolColors.White, KolColors.Black), 0.01)
        assertEquals(19.56, contrastRatio(KolColors.Yellow, KolColors.Black), 0.01)
    }
}
