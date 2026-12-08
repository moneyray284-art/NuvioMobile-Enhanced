package com.nuvio.app.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

data class ThemeColorPalette(
    val secondary: Color,
    val secondaryVariant: Color,
    val accentGradient: List<Color> = listOf(secondary),
    val nativeAccentHex: String,
    val onSecondary: Color = Color.White,
    val onSecondaryVariant: Color = Color.White,
    val focusRing: Color,
    val focusBackground: Color,
    val background: Color = Color(0xFF0D0D0D),
    val backgroundElevated: Color = Color(0xFF1A1A1A),
    val backgroundCard: Color = Color(0xFF242424),
)

object ThemeColors {

    val Gold = ThemeColorPalette(
        secondary = Color(0xFFE8A91C),
        secondaryVariant = Color(0xFF9A6200),
        accentGradient = listOf(
            Color(0xFF8A5700),
            Color(0xFFE8A91C),
            Color(0xFFFFF1A8),
            Color(0xFFFFD45C),
            Color(0xFF9A6200),
        ),
        nativeAccentHex = "#FFD45C",
        onSecondary = Color(0xFF111111),
        onSecondaryVariant = Color.White,
        focusRing = Color(0xFFFFD45C),
        focusBackground = Color(0xFF3D2D1A),
        background = Color(0xFF0F0E0B),
        backgroundElevated = Color(0xFF1D1A14),
        backgroundCard = Color(0xFF262116),
    )

    val Jade = ThemeColorPalette(
        secondary = Color(0xFF22D37C),
        secondaryVariant = Color(0xFF0BBF9A),
        accentGradient = listOf(Color(0xFF7BF08D), Color(0xFF22D37C), Color(0xFF0BBF9A)),
        nativeAccentHex = "#7BF08D",
        onSecondary = Color(0xFF111111),
        onSecondaryVariant = Color(0xFF111111),
        focusRing = Color(0xFF7BF08D),
        focusBackground = Color(0xFF153A2C),
        background = Color(0xFF0B0F0D),
        backgroundElevated = Color(0xFF141D18),
        backgroundCard = Color(0xFF16251D),
    )

    val RoseGold = ThemeColorPalette(
        secondary = Color(0xFFEC70A9),
        secondaryVariant = Color(0xFFB75AFF),
        accentGradient = listOf(Color(0xFFB75AFF), Color(0xFFEC70A9), Color(0xFFFFB37A)),
        nativeAccentHex = "#FFB37A",
        onSecondary = Color(0xFF111111),
        onSecondaryVariant = Color.White,
        focusRing = Color(0xFFFFB37A),
        focusBackground = Color(0xFF442037),
        background = Color(0xFF100C0F),
        backgroundElevated = Color(0xFF1F161D),
        backgroundCard = Color(0xFF281A24),
    )

    val ArcticBlue = ThemeColorPalette(
        secondary = Color(0xFF3185F5),
        secondaryVariant = Color(0xFF4D55E8),
        accentGradient = listOf(Color(0xFF4DE3FF), Color(0xFF3185F5), Color(0xFF4D55E8)),
        nativeAccentHex = "#4DE3FF",
        onSecondary = Color.White,
        onSecondaryVariant = Color.White,
        focusRing = Color(0xFF4DE3FF),
        focusBackground = Color(0xFF172844),
        background = Color(0xFF0B0E14),
        backgroundElevated = Color(0xFF141A24),
        backgroundCard = Color(0xFF161E2A),
    )

    val Graphite = ThemeColorPalette(
        secondary = Color(0xFFAAB2BE),
        secondaryVariant = Color(0xFF687381),
        accentGradient = listOf(Color(0xFFF3F5F7), Color(0xFFAAB2BE), Color(0xFF687381)),
        nativeAccentHex = "#F3F5F7",
        onSecondary = Color(0xFF111111),
        onSecondaryVariant = Color(0xFFFFFFFF),
        focusRing = Color(0xFFF3F5F7),
        focusBackground = Color(0xFF30343A),
        background = Color(0xFF0C0D0F),
        backgroundElevated = Color(0xFF17191D),
        backgroundCard = Color(0xFF20242A),
    )

    val CopperEmber = ThemeColorPalette(
        secondary = Color(0xFFFF6B35), secondaryVariant = Color(0xFFB83B1D),
        accentGradient = listOf(Color(0xFFFFB56B), Color(0xFFFF6B35), Color(0xFFB83B1D)),
        nativeAccentHex = "#FF6B35", onSecondary = Color(0xFF111111), onSecondaryVariant = Color(0xFF111111),
        focusRing = Color(0xFFFFB56B), focusBackground = Color(0xFF3A1E14),
        background = Color(0xFF110C0A), backgroundElevated = Color(0xFF1E1511), backgroundCard = Color(0xFF291C16),
    )

    val Champagne = ThemeColorPalette(
        secondary = Color(0xFFD4B483), secondaryVariant = Color(0xFF9A7B4F),
        accentGradient = listOf(Color(0xFFF7E7CE), Color(0xFFD4B483), Color(0xFF9A7B4F)),
        nativeAccentHex = "#D4B483", onSecondary = Color(0xFF111111), onSecondaryVariant = Color(0xFF111111),
        focusRing = Color(0xFFF7E7CE), focusBackground = Color(0xFF362D20),
        background = Color(0xFF0F0E0C), backgroundElevated = Color(0xFF1C1A16), backgroundCard = Color(0xFF26221C),
    )

    val ScarletCinema = ThemeColorPalette(
        secondary = Color(0xFFFF2E3B), secondaryVariant = Color(0xFFA81020),
        accentGradient = listOf(Color(0xFFFF784F), Color(0xFFFF2E3B), Color(0xFFA81020)),
        nativeAccentHex = "#FF2E3B", onSecondary = Color.White, onSecondaryVariant = Color.White,
        focusRing = Color(0xFFFF5C5C), focusBackground = Color(0xFF3D1418),
        background = Color(0xFF110A0B), backgroundElevated = Color(0xFF1E1214), backgroundCard = Color(0xFF29171A),
    )

    val Glacier = ThemeColorPalette(
        secondary = Color(0xFF38BDF8), secondaryVariant = Color(0xFF0284C7),
        accentGradient = listOf(Color(0xFFB2F5EA), Color(0xFF38BDF8), Color(0xFF0284C7)),
        nativeAccentHex = "#38BDF8", onSecondary = Color(0xFF0A1014), onSecondaryVariant = Color(0xFF0A1014),
        focusRing = Color(0xFF7DD3FC), focusBackground = Color(0xFF122B3A),
        background = Color(0xFF0A0E12), backgroundElevated = Color(0xFF121922), backgroundCard = Color(0xFF18222E),
    )

    val Cobalt = ThemeColorPalette(
        secondary = Color(0xFF4F46E5), secondaryVariant = Color(0xFF2563EB),
        accentGradient = listOf(Color(0xFF818CF8), Color(0xFF4F46E5), Color(0xFF2563EB)),
        nativeAccentHex = "#4F46E5", onSecondary = Color.White, onSecondaryVariant = Color.White,
        focusRing = Color(0xFF818CF8), focusBackground = Color(0xFF1A1D42),
        background = Color(0xFF0A0B14), backgroundElevated = Color(0xFF131526), backgroundCard = Color(0xFF1B1E36),
    )

    val AbyssalTeal = ThemeColorPalette(
        secondary = Color(0xFF0D9488), secondaryVariant = Color(0xFF115E59),
        accentGradient = listOf(Color(0xFF5EEAD4), Color(0xFF0D9488), Color(0xFF115E59)),
        nativeAccentHex = "#0D9488", onSecondary = Color(0xFF091010), onSecondaryVariant = Color(0xFF091010),
        focusRing = Color(0xFF5EEAD4), focusBackground = Color(0xFF113330),
        background = Color(0xFF091010), backgroundElevated = Color(0xFF111C1C), backgroundCard = Color(0xFF172726),
    )

    val CyberCyan = ThemeColorPalette(
        secondary = Color(0xFF00BBF9), secondaryVariant = Color(0xFF5E60CE),
        accentGradient = listOf(Color(0xFF00F5D4), Color(0xFF00BBF9), Color(0xFF5E60CE)),
        nativeAccentHex = "#00BBF9", onSecondary = Color(0xFF090C14), onSecondaryVariant = Color.White,
        focusRing = Color(0xFF00F5D4), focusBackground = Color(0xFF0F2E36),
        background = Color(0xFF090C14), backgroundElevated = Color(0xFF111726), backgroundCard = Color(0xFF172033),
    )

    val LavenderHaze = ThemeColorPalette(
        secondary = Color(0xFFA78BFA), secondaryVariant = Color(0xFF7C3AED),
        accentGradient = listOf(Color(0xFFE9D5FF), Color(0xFFA78BFA), Color(0xFF7C3AED)),
        nativeAccentHex = "#A78BFA", onSecondary = Color(0xFF111111), onSecondaryVariant = Color.White,
        focusRing = Color(0xFFC4B5FD), focusBackground = Color(0xFF271C42),
        background = Color(0xFF0C0A14), backgroundElevated = Color(0xFF161224), backgroundCard = Color(0xFF1F1A33),
    )

    val Sakura = ThemeColorPalette(
        secondary = Color(0xFFF472B6), secondaryVariant = Color(0xFFC084FC),
        accentGradient = listOf(Color(0xFFFBCFE8), Color(0xFFF472B6), Color(0xFFC084FC)),
        nativeAccentHex = "#F472B6", onSecondary = Color(0xFF111111), onSecondaryVariant = Color.White,
        focusRing = Color(0xFFF9A8D4), focusBackground = Color(0xFF381A2D),
        background = Color(0xFF100B10), backgroundElevated = Color(0xFF1C131C), backgroundCard = Color(0xFF261A26),
    )

    val Matcha = ThemeColorPalette(
        secondary = Color(0xFF4ADE80), secondaryVariant = Color(0xFF15803D),
        accentGradient = listOf(Color(0xFFBEF264), Color(0xFF4ADE80), Color(0xFF15803D)),
        nativeAccentHex = "#4ADE80", onSecondary = Color(0xFF0A0F0B), onSecondaryVariant = Color.White,
        focusRing = Color(0xFFA3E635), focusBackground = Color(0xFF1B3318),
        background = Color(0xFF0A0F0B), backgroundElevated = Color(0xFF131C14), backgroundCard = Color(0xFF1B281C),
    )

    val White = ThemeColorPalette(
        secondary = Color(0xFFF5F5F5),
        secondaryVariant = Color(0xFFE0E0E0),
        nativeAccentHex = "#F5F5F5",
        onSecondary = Color(0xFF111111),
        onSecondaryVariant = Color(0xFF111111),
        focusRing = Color(0xFFFFFFFF),
        focusBackground = Color(0xFF303030),
        background = Color(0xFF0D0D0D),
        backgroundElevated = Color(0xFF1A1A1A),
        backgroundCard = Color(0xFF222222),
    )

    val Sunset = ThemeColorPalette(
        secondary = Color(0xFFEC4899),
        secondaryVariant = Color(0xFFF97316),
        accentGradient = listOf(
            Color(0xFFF43F5E),
            Color(0xFFF97316),
            Color(0xFFEC4899),
            Color(0xFFF43F5E),
        ),
        nativeAccentHex = "#EC4899",
        focusRing = Color(0xFFEC4899),
        focusBackground = Color(0xFF3D1A2A),
        background = Color(0xFF100B0E),
        backgroundElevated = Color(0xFF1E141B),
        backgroundCard = Color(0xFF261822),
    )

    val Amethyst = ThemeColorPalette(
        secondary = Color(0xFFA855F7),
        secondaryVariant = Color(0xFFEC4899),
        accentGradient = listOf(
            Color(0xFF7C3AED),
            Color(0xFFEC4899),
            Color(0xFF38BDF8),
            Color(0xFF7C3AED),
        ),
        nativeAccentHex = "#A855F7",
        focusRing = Color(0xFFA855F7),
        focusBackground = Color(0xFF25183D),
        background = Color(0xFF0B0B14),
        backgroundElevated = Color(0xFF151424),
        backgroundCard = Color(0xFF1C1B2F),
    )

    val AuroraVeil = ThemeColorPalette(
        secondary = Color(0xFF2DD4BF),
        secondaryVariant = Color(0xFF6366F1),
        accentGradient = listOf(
            Color(0xFF0EA5E9),
            Color(0xFF6366F1),
            Color(0xFF2DD4BF),
            Color(0xFF0EA5E9),
        ),
        nativeAccentHex = "#2DD4BF",
        focusRing = Color(0xFF2DD4BF),
        focusBackground = Color(0xFF102B31),
        background = Color(0xFF090C12),
        backgroundElevated = Color(0xFF141923),
        backgroundCard = Color(0xFF1B222D),
    )

    val VelvetEclipse = ThemeColorPalette(
        secondary = Color(0xFFF43F5E),
        secondaryVariant = Color(0xFF9333EA),
        accentGradient = listOf(
            Color(0xFFBE123C),
            Color(0xFF9333EA),
            Color(0xFFF43F5E),
            Color(0xFFBE123C),
        ),
        nativeAccentHex = "#F43F5E",
        focusRing = Color(0xFFF43F5E),
        focusBackground = Color(0xFF321522),
        background = Color(0xFF090C12),
        backgroundElevated = Color(0xFF141923),
        backgroundCard = Color(0xFF241A23),
    )

    val MidnightTide = ThemeColorPalette(
        secondary = Color(0xFF6B8CAE),
        secondaryVariant = Color(0xFF3B2F63),
        accentGradient = listOf(
            Color(0xFF1E3A5F),
            Color(0xFF3B2F63),
            Color(0xFF0F4C5C),
            Color(0xFF1E3A5F),
        ),
        nativeAccentHex = "#6B8CAE",
        focusRing = Color(0xFF6B8CAE),
        focusBackground = Color(0xFF1A2534),
        background = Color(0xFF090C12),
        backgroundElevated = Color(0xFF141923),
        backgroundCard = Color(0xFF1B222D),
    )

    val NordicPine = ThemeColorPalette(
        secondary = Color(0xFF5F8D84),
        secondaryVariant = Color(0xFF365E57),
        accentGradient = listOf(
            Color(0xFF162B28),
            Color(0xFF244741),
            Color(0xFF365E57),
            Color(0xFF1B3531),
        ),
        nativeAccentHex = "#5F8D84",
        onSecondary = Color.White,
        onSecondaryVariant = Color.White,
        focusRing = Color(0xFF5F8D84),
        focusBackground = Color(0xFF1C332F),
        background = Color(0xFF0B1110),
        backgroundElevated = Color(0xFF141D1B),
        backgroundCard = Color(0xFF1B2724),
    )

    val SmokedMerlot = ThemeColorPalette(
        secondary = Color(0xFFA66376),
        secondaryVariant = Color(0xFF6E3446),
        accentGradient = listOf(
            Color(0xFF2D161E),
            Color(0xFF522534),
            Color(0xFF6E3446),
            Color(0xFF381B25),
        ),
        nativeAccentHex = "#A66376",
        onSecondary = Color.White,
        onSecondaryVariant = Color.White,
        focusRing = Color(0xFFA66376),
        focusBackground = Color(0xFF351D27),
        background = Color(0xFF120B0E),
        backgroundElevated = Color(0xFF20151A),
        backgroundCard = Color(0xFF2B1B22),
    )

    fun getColorPalette(
        theme: AppTheme,
        customColors: CustomThemeColors = CustomThemeColors.Default,
    ): ThemeColorPalette = when (theme) {
        AppTheme.CUSTOM -> customColors.toColorPalette()
        AppTheme.GOLD -> Gold
        AppTheme.JADE -> Jade
        AppTheme.ROSE_GOLD -> RoseGold
        AppTheme.ARCTIC_BLUE -> ArcticBlue
        AppTheme.GRAPHITE -> Graphite
        AppTheme.COPPER_EMBER -> CopperEmber
        AppTheme.CHAMPAGNE -> Champagne
        AppTheme.SCARLET_CINEMA -> ScarletCinema
        AppTheme.GLACIER -> Glacier
        AppTheme.COBALT -> Cobalt
        AppTheme.ABYSSAL_TEAL -> AbyssalTeal
        AppTheme.CYBER_CYAN -> CyberCyan
        AppTheme.LAVENDER_HAZE -> LavenderHaze
        AppTheme.SAKURA -> Sakura
        AppTheme.MATCHA -> Matcha
        AppTheme.WHITE -> White
        AppTheme.SUNSET -> Sunset
        AppTheme.AMETHYST -> Amethyst
        AppTheme.AURORA_VEIL -> AuroraVeil
        AppTheme.VELVET_ECLIPSE -> VelvetEclipse
        AppTheme.MIDNIGHT_TIDE -> MidnightTide
        AppTheme.NORDIC_PINE -> NordicPine
        AppTheme.SMOKED_MERLOT -> SmokedMerlot
    }
}

/** Blend gradient theme accents onto the fixed dark surface at the chosen opacity. */
fun ThemeColorPalette.withGradientOpacity(opacity: Float): ThemeColorPalette {
    val base = Color(0xFF141923)
    fun blend(color: Color) = androidx.compose.ui.graphics.lerp(base, color, opacity.coerceIn(0.15f, 1f))
    val blendedSecondary = blend(secondary)
    return copy(
        secondary = blendedSecondary,
        secondaryVariant = blend(secondaryVariant),
        accentGradient = accentGradient.map(::blend),
        nativeAccentHex = formatHexColor(blendedSecondary.toArgb() and 0xFFFFFF),
        onSecondary = if (opacity < 0.68f) Color.White else onSecondary,
        onSecondaryVariant = if (opacity < 0.68f) Color.White else onSecondaryVariant,
        focusRing = blend(focusRing),
    )
}
