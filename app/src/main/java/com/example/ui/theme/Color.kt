package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Light Mode Tokens (Soft, airy bubbly Arctic Mist palette)
val LightBackground = Color(0xFFF0F5FA)
val LightCard = Color(0xFFFFFFFF)
val LightInk = Color(0xFF0E2230)
val LightMuted = Color(0xFF5F7487)
val LightLine = Color(0xFFD5E1EB)
val LightWarning = Color(0xFFB4531A)
val LightDanger = Color(0xFFB42318)

// Dark Mode Tokens (Neutral true studio dark — zero blue cast)
val DarkBackground = Color(0xFF0A0A0B)
val DarkCard = Color(0xFF141416)
val DarkInk = Color(0xFFF4F4F6)
val DarkMuted = Color(0xFF9C9CA3)
val DarkLine = Color(0xFF27272B)
val DarkWarning = Color(0xFFF0A066)
val DarkDanger = Color(0xFFFF8A80)

// Workflow Status Colors
val StatusIdeaColor = Color(0xFF8A96A3)
val StatusWritingColor = Color(0xFFE0A030)
val StatusRecordingColor = Color(0xFFE5484D)
val StatusMixingColor = Color(0xFF9B6CF0)
val StatusFinishedColor = Color(0xFF30A46C)

data class HslColor(
    val h: Int,
    val s: Int,
    val l: Int
) {
    fun toComposeColor(): Color {
        val hf = (h.coerceIn(0, 360) % 360).toFloat()
        val sf = s.coerceIn(0, 100) / 100f
        val lf = l.coerceIn(0, 100) / 100f

        val c = (1f - abs(2f * lf - 1f)) * sf
        val x = c * (1f - abs((hf / 60f) % 2f - 1f))
        val m = lf - c / 2f

        val (r1, g1, b1) = when {
            hf < 60f -> Triple(c, x, 0f)
            hf < 120f -> Triple(x, c, 0f)
            hf < 180f -> Triple(0f, c, x)
            hf < 240f -> Triple(0f, x, c)
            hf < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
            alpha = 1f
        )
    }

    fun toHexString(): String {
        val color = toComposeColor()
        val r = (color.red * 255f).roundToInt().coerceIn(0, 255)
        val g = (color.green * 255f).roundToInt().coerceIn(0, 255)
        val b = (color.blue * 255f).roundToInt().coerceIn(0, 255)
        return String.format("#%02X%02X%02X", r, g, b)
    }
}

private val hexColorRegex = Regex("^#?([0-9a-fA-F]{6})$")

fun parseHexToHsl(raw: String): HslColor? {
    val match = hexColorRegex.matchEntire(raw.trim()) ?: return null
    val hex = match.groupValues[1]
    val rgb = hex.toIntOrNull(16) ?: return null
    val r = ((rgb shr 16) and 0xFF) / 255f
    val g = ((rgb shr 8) and 0xFF) / 255f
    val b = (rgb and 0xFF) / 255f

    val cMax = max(r, max(g, b))
    val cMin = min(r, min(g, b))
    val delta = cMax - cMin

    val l = (cMax + cMin) / 2f
    val s = if (delta == 0f) 0f else delta / (1f - abs(2f * l - 1f))
    val hDeg = when {
        delta == 0f -> 0f
        cMax == r -> 60f * (((g - b) / delta) % 6f)
        cMax == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    val normalizedH = ((hDeg.roundToInt() % 360) + 360) % 360
    return HslColor(
        h = normalizedH,
        s = (s * 100f).roundToInt().coerceIn(0, 100),
        l = (l * 100f).roundToInt().coerceIn(0, 100)
    )
}

