package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class DisplayNameFontOption(
    val key: String,
    val label: String,
    val fontFamily: FontFamily
)

val DisplayNameFontOptions = listOf(
    DisplayNameFontOption("default", "Default", FontFamily.SansSerif),
    DisplayNameFontOption("outfit", "Outfit", OutfitFontFamily),
    DisplayNameFontOption("lora", "Lora", LoraFontFamily),
    DisplayNameFontOption("mono", "Mono", JetBrainsMonoFontFamily),
    DisplayNameFontOption("serif", "Serif", FontFamily.Serif),
    DisplayNameFontOption("cursive", "Script", FontFamily.Cursive)
)

fun resolveDisplayNameFontFamily(fontKey: String): FontFamily =
    DisplayNameFontOptions.firstOrNull { it.key == fontKey.trim().lowercase() }?.fontFamily
        ?: OutfitFontFamily

fun Color.contrastRatioWith(other: Color): Double {
    val l1 = luminance().toDouble()
    val l2 = other.luminance().toDouble()
    val lighter = max(l1, l2) + 0.05
    val darker = min(l1, l2) + 0.05
    return lighter / darker
}

fun computeContrastingOnColor(colorA: Color, colorB: Color = colorA): Color {
    val avgLum = (colorA.luminance() + colorB.luminance()) * 0.5f
    return if (avgLum > 0.38f) Color(0xFF111116) else Color.White
}

fun ensureReadableColorOnBackground(
    candidate: Color,
    background: Color,
    fallback: Color = computeContrastingOnColor(background)
): Color {
    if (candidate.contrastRatioWith(background) >= 3.2) return candidate
    val toward = if (background.luminance() > 0.42f) Color(0xFF111116) else Color(0xFFF7F9FB)
    for (step in 1..10) {
        val candidateMixed = lerp(candidate, toward, step * 0.1f)
        if (candidateMixed.contrastRatioWith(background) >= 3.6) {
            return candidateMixed
        }
    }
    return fallback
}

fun angledLinearGradientBrush(
    colors: List<Color>,
    angleDeg: Int = 135
): Brush {
    if (colors.isEmpty()) return Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
    val safeColors = if (colors.size == 1) listOf(colors[0], colors[0]) else colors
    val normalizedAngle = ((angleDeg % 360) + 360) % 360
    return object : ShaderBrush() {
        override fun createShader(size: Size): Shader {
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)
            val rad = Math.toRadians(normalizedAngle.toDouble())
            val dx = cos(rad).toFloat()
            val dy = sin(rad).toFloat()
            val cx = w * 0.5f
            val cy = h * 0.5f
            val halfExtent = ((abs(dx) * w) + (abs(dy) * h)) * 0.5f
            val start = Offset(cx - dx * halfExtent, cy - dy * halfExtent)
            val end = Offset(cx + dx * halfExtent, cy + dy * halfExtent)
            return LinearGradientShader(
                from = start,
                to = end,
                colors = safeColors
            )
        }
    }
}

@Immutable
data class StudioAccentTheme(
    val primaryColor: Color = HslColor(222, 88, 38).toComposeColor(),
    val secondaryColor: Color = HslColor(198, 94, 64).toComposeColor(),
    val isGradient: Boolean = true,
    val accentAngleDeg: Int = 135,
    val onAccent: Color = Color.White,
    val isDark: Boolean = true,
    val fxEnabled: Boolean = true,
    val fxSpeed: Float = 0.25f,
    val warningColor: Color = DarkWarning,
    val mutedColor: Color = DarkMuted,
    val borderColor: Color = DarkLine,
    val cardColor: Color = DarkCard,
    val bgColor: Color = DarkBackground,
    val profileBackdropBrush: Brush? = null
) {
    val accentBrush: Brush
        get() = if (isGradient) {
            angledLinearGradientBrush(listOf(primaryColor, secondaryColor), accentAngleDeg)
        } else {
            Brush.linearGradient(listOf(primaryColor, primaryColor))
        }

    val softTintColor: Color
        get() = primaryColor.copy(alpha = if (isDark) 0.16f else 0.10f)

    val softCardBorder: Color
        get() = if (isDark) borderColor.copy(alpha = 0.9f) else borderColor.copy(alpha = 0.75f)
}

val LocalStudioTheme = staticCompositionLocalOf { StudioAccentTheme() }

val AbsoluteZeroShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AbsoluteZeroTheme(
    themeMode: String = "dark",
    accentMode: String = "grad",
    accentA: HslColor = HslColor(222, 88, 38),
    accentB: HslColor = HslColor(198, 94, 64),
    accentAngleDeg: Int = 135,
    fxEnabled: Boolean = true,
    fxSpeed: Float = 0.25f,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }

    val primary = accentA.toComposeColor()
    val secondary = accentB.toComposeColor()
    val isGrad = accentMode == "grad"
    val onAccent = if (isGrad) computeContrastingOnColor(primary, secondary) else computeContrastingOnColor(primary)

    val bg = if (useDark) DarkBackground else LightBackground
    val card = if (useDark) DarkCard else LightCard
    val ink = if (useDark) DarkInk else LightInk
    val muted = if (useDark) DarkMuted else LightMuted
    val line = if (useDark) DarkLine else LightLine

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onAccent,
            secondary = secondary,
            onSecondary = onAccent,
            background = bg,
            onBackground = ink,
            surface = card,
            onSurface = ink,
            surfaceVariant = Color(0xFF1D1D20),
            onSurfaceVariant = muted,
            outline = line,
            outlineVariant = line,
            error = DarkDanger,
            onError = Color(0xFF2B0808)
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onAccent,
            secondary = secondary,
            onSecondary = onAccent,
            background = bg,
            onBackground = ink,
            surface = card,
            onSurface = ink,
            surfaceVariant = Color(0xFFE5EEF6),
            onSurfaceVariant = muted,
            outline = line,
            outlineVariant = line,
            error = LightDanger,
            onError = Color.White
        )
    }

    val studioTheme = StudioAccentTheme(
        primaryColor = primary,
        secondaryColor = secondary,
        isGradient = isGrad,
        accentAngleDeg = ((accentAngleDeg % 360) + 360) % 360,
        onAccent = onAccent,
        isDark = useDark,
        fxEnabled = fxEnabled,
        fxSpeed = fxSpeed.coerceIn(0.25f, 3.0f),
        warningColor = if (useDark) DarkWarning else LightWarning,
        mutedColor = muted,
        borderColor = line,
        cardColor = card,
        bgColor = bg,
        profileBackdropBrush = null
    )

    CompositionLocalProvider(LocalStudioTheme provides studioTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AbsoluteZeroTypography,
            shapes = AbsoluteZeroShapes,
            content = content
        )
    }
}

@Composable
fun ProvideProfileTheme(
    uiTheme: String = "",
    themeMode: String = "",
    accentA: HslColor = HslColor(222, 88, 38),
    accentB: HslColor = HslColor(198, 94, 64),
    angleDeg: Int = 135,
    content: @Composable () -> Unit
) {
    val hasAccentTint = themeMode == "solid" || themeMode == "grad"
    val hasUiOverride = uiTheme == "dark" || uiTheme == "light"
    if (!hasUiOverride && !hasAccentTint) {
        content()
        return
    }
    val baseTheme = LocalStudioTheme.current
    val useDark = when (uiTheme) {
        "dark" -> true
        "light" -> false
        else -> baseTheme.isDark
    }

    val baseBg = if (useDark) DarkBackground else LightBackground
    val baseCard = if (useDark) DarkCard else LightCard
    val baseSurfaceVariant = if (useDark) Color(0xFF1D1D20) else Color(0xFFE5EEF6)
    val baseLine = if (useDark) DarkLine else LightLine

    val tintA = accentA.toComposeColor()
    val tintB = if (themeMode == "grad") accentB.toComposeColor() else tintA
    val normAngle = ((angleDeg % 360) + 360) % 360

    val profileBg = if (hasAccentTint) lerp(baseBg, tintA, if (useDark) 0.22f else 0.14f) else baseBg
    val profileCard = if (hasAccentTint) lerp(baseCard, tintB, if (useDark) 0.16f else 0.11f) else baseCard
    val profileSurfaceVar = if (hasAccentTint) lerp(baseSurfaceVariant, tintB, if (useDark) 0.18f else 0.12f) else baseSurfaceVariant
    val profileLine = if (hasAccentTint) lerp(baseLine, tintA, 0.26f) else baseLine
    val profileBackdropBrush = if (hasAccentTint) {
        val stopA = lerp(baseBg, tintA, if (useDark) 0.28f else 0.18f)
        val stopB = lerp(baseBg, tintB, if (useDark) 0.24f else 0.15f)
        angledLinearGradientBrush(listOf(stopA, stopB), normAngle)
    } else null

    val onBg = computeContrastingOnColor(profileBg)
    val onCard = computeContrastingOnColor(profileCard)
    val ink = if (useDark) DarkInk else LightInk
    val resolvedOnBg = ensureReadableColorOnBackground(ink, profileBg, onBg)
    val resolvedOnSurface = ensureReadableColorOnBackground(ink, profileCard, onCard)
    val mutedBase = if (useDark) DarkMuted else LightMuted
    val resolvedMuted = ensureReadableColorOnBackground(
        candidate = mutedBase,
        background = profileCard,
        fallback = if (profileCard.luminance() > 0.42f) Color(0xFF475569) else Color(0xFFA1A1AA)
    )

    val resolvedPrimary = ensureReadableColorOnBackground(
        candidate = if (hasAccentTint) tintA else baseTheme.primaryColor,
        background = profileCard
    )
    val resolvedSecondary = ensureReadableColorOnBackground(
        candidate = if (hasAccentTint) tintB else baseTheme.secondaryColor,
        background = profileCard
    )
    val buttonPrimary = if (hasAccentTint) tintA else baseTheme.primaryColor
    val buttonSecondary = if (hasAccentTint) tintB else baseTheme.secondaryColor
    val isGrad = if (hasAccentTint) themeMode == "grad" else baseTheme.isGradient
    val onAccent = if (isGrad) computeContrastingOnColor(buttonPrimary, buttonSecondary) else computeContrastingOnColor(buttonPrimary)

    val overrideColorScheme = if (useDark) {
        darkColorScheme(
            primary = buttonPrimary,
            onPrimary = onAccent,
            secondary = buttonSecondary,
            onSecondary = onAccent,
            background = profileBg,
            onBackground = resolvedOnBg,
            surface = profileCard,
            onSurface = resolvedOnSurface,
            surfaceVariant = profileSurfaceVar,
            onSurfaceVariant = resolvedMuted,
            outline = profileLine,
            outlineVariant = profileLine,
            error = DarkDanger,
            onError = Color(0xFF2B0808)
        )
    } else {
        lightColorScheme(
            primary = buttonPrimary,
            onPrimary = onAccent,
            secondary = buttonSecondary,
            onSecondary = onAccent,
            background = profileBg,
            onBackground = resolvedOnBg,
            surface = profileCard,
            onSurface = resolvedOnSurface,
            surfaceVariant = profileSurfaceVar,
            onSurfaceVariant = resolvedMuted,
            outline = profileLine,
            outlineVariant = profileLine,
            error = LightDanger,
            onError = Color.White
        )
    }

    val overrideTheme = baseTheme.copy(
        primaryColor = resolvedPrimary,
        secondaryColor = resolvedSecondary,
        isGradient = isGrad,
        accentAngleDeg = normAngle,
        onAccent = onAccent,
        isDark = useDark,
        warningColor = if (useDark) DarkWarning else LightWarning,
        mutedColor = resolvedMuted,
        borderColor = profileLine,
        cardColor = profileCard,
        bgColor = profileBg,
        profileBackdropBrush = profileBackdropBrush
    )

    CompositionLocalProvider(LocalStudioTheme provides overrideTheme) {
        MaterialTheme(
            colorScheme = overrideColorScheme,
            content = content
        )
    }
}
