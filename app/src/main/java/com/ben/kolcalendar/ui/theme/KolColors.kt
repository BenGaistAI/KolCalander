package com.ben.kolcalendar.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/**
 * The ENTIRE palette. Black background; buttons are solid bright colors with black text.
 * No grays, pastels or gradients. [ContrastTest] enforces >= 7:1 (WCAG AAA) for every pair used.
 *
 * Each color has ONE meaning everywhere, so the grandfather can tell screens apart by color
 * (always alongside a big icon + label, never color alone):
 *  - Yellow: "ask" (home screen)
 *  - White:  "new reminder" on the home screen
 *  - Blue:   the new-reminder screen (its buttons and title)
 *  - Green:  yes / confirm
 *  - Red:    no / cancel
 *  - Orange: a reminder is ringing (alarm screen)
 */
object KolColors {
    val Black = Color(0xFF000000)
    val Yellow = Color(0xFFFFFF00)
    val White = Color(0xFFFFFFFF)
    val Blue = Color(0xFF00E5FF)
    val Green = Color(0xFF00E676)
    val Red = Color(0xFFFF8A80)
    val Orange = Color(0xFFFFAB00)
}

/** WCAG 2.x contrast ratio between two opaque colors (1.0 .. 21.0). */
fun contrastRatio(a: Color, b: Color): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    val (hi, lo) = if (la >= lb) la to lb else lb to la
    return (hi + 0.05) / (lo + 0.05)
}

private fun relativeLuminance(c: Color): Double {
    fun channel(v: Float): Double {
        val s = v.toDouble()
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
}
