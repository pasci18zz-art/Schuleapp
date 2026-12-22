package de.schulplaner.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Farbwelt der App: Hauptfarbe (hell/dunkel) und der Verlauf der großen Kacheln. Gilt nur für dieses Gerät. */
enum class Accent(val key: String, val label: String, val light: Long, val dark: Long, val heroA: Long, val heroB: Long) {
    INDIGO("indigo", "Indigo", 0xFF4F5BD5, 0xFF8E99FF, 0xFF4F5BD5, 0xFF8A5CE0),
    BLUE("blau", "Ozean", 0xFF2469CF, 0xFF7FB2FF, 0xFF2563D0, 0xFF1FA2CF),
    TEAL("tuerkis", "Lagune", 0xFF0C7F7B, 0xFF5FD6CE, 0xFF0B7C80, 0xFF23A578),
    GREEN("gruen", "Wald", 0xFF27794B, 0xFF7AD69A, 0xFF23744A, 0xFF6FA02E),
    ORANGE("orange", "Sunset", 0xFFC2500F, 0xFFFFA86B, 0xFFDB4F2C, 0xFFF09A2A),
    RED("rot", "Kirsche", 0xFFC22F45, 0xFFFF8B97, 0xFFB92B47, 0xFFEC6A46),
    PINK("pink", "Beere", 0xFFBE2F80, 0xFFFF92CB, 0xFFC22F80, 0xFF8347DC),
    VIOLET("violett", "Galaxie", 0xFF7440CB, 0xFFBC9BFF, 0xFF4B2AA8, 0xFFBE46C4),
    ;

    companion object {
        /** Passt sich dem Design-Thema an (Winter eisblau, Weihnachten tannengrün …). */
        const val AUTO = "auto"

        fun of(key: String): Accent? = entries.firstOrNull { it.key == key }
    }
}

private class Look(val light: Long, val dark: Long, val a: Long, val b: Long)

private fun seasonLook(s: Season): Look? = when (s) {
    Season.STANDARD -> null
    Season.SPRING -> Look(0xFFB93A78, 0xFFFF9CC8, 0xFFC63F7E, 0xFFF08A6B)
    Season.SUMMER -> Look(0xFFC2560C, 0xFFFFB45E, 0xFFE8612F, 0xFFF5A623)
    Season.AUTUMN -> Look(0xFFA8501A, 0xFFF2A65E, 0xFFA1431C, 0xFFD88A2A)
    Season.WINTER -> Look(0xFF2B6CC4, 0xFF8CC2FF, 0xFF2A62BE, 0xFF7A6BE0)
    Season.XMAS -> Look(0xFF1B7A4F, 0xFF76D6A4, 0xFFA61F30, 0xFFD6473A)
}

/** Setzt Hauptfarbe und Verlauf; ohne feste Wahl richtet sich beides nach dem Thema. */
fun SchulColors.withAccent(key: String, season: Season): SchulColors {
    val fixed = Accent.of(key)
    val look = when {
        fixed != null -> Look(fixed.light, fixed.dark, fixed.heroA, fixed.heroB)
        else -> seasonLook(season) ?: return this
    }
    val main = Color(if (isDark) look.dark else look.light)
    val a = Color(look.a)
    val b = Color(look.b)
    val black = Color.Black
    return copy(
        accent = main,
        accentSoft = if (isDark) lerp(Color(0xFF14171D), main, 0.22f) else lerp(Color.White, main, 0.11f),
        heroStart = if (isDark) lerp(a, black, 0.20f) else a,
        heroEnd = if (isDark) lerp(b, black, 0.26f) else b,
        // Ohne Jahreszeit färbt die Hauptfarbe auch das Licht im Hintergrund.
        orb1 = if (season == Season.STANDARD) a.copy(alpha = if (isDark) 0.50f else 0.55f) else orb1,
        orb2 = if (season == Season.STANDARD) b.copy(alpha = if (isDark) 0.36f else 0.48f) else orb2,
    )
}
