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

    val LiquidChrome = ThemeColorPalette(
        secondary = Color(0xFFCBD5E1),
        secondaryVariant = Color(0xFF64748B),
        accentGradient = listOf(
            Color(0xFF64748B),
            Color(0xFFCBD5E1),
            Color(0xFFF8FAFC),
            Color(0xFF94A3B8),
            Color(0xFF475569),
        ),
        nativeAccentHex = "#E2E8F0",
        onSecondary = Color(0xFF090B0E),
        onSecondaryVariant = Color.White,
        focusRing = Color(0xFFF8FAFC),
        focusBackground = Color(0xFF232832),
        background = Color(0xFF07080A),
        backgroundElevated = Color(0xFF121418),
        backgroundCard = Color(0xFF1A1D24),
    )

    val CrimsonCarbon = ThemeColorPalette(
        secondary = Color(0xFFFF1E42),
        secondaryVariant = Color(0xFF7F1D1D),
        accentGradient = listOf(
            Color(0xFF7F1D1D),
            Color(0xFFFF1E42),
            Color(0xFFD91A3C),
            Color(0xFFB5122F),
        ),
        nativeAccentHex = "#FF1E42",
        onSecondary = Color.White,
        onSecondaryVariant = Color.White,
        focusRing = Color(0xFFFF4D6D),
        focusBackground = Color(0xFF3A121C),
        background = Color(0xFF0B0708),
        backgroundElevated = Color(0xFF181012),
        backgroundCard = Color(0xFF24161A),
    )

    val RacingEmerald = ThemeColorPalette(
        secondary = Color(0xFF10B981),
        secondaryVariant = Color(0xFF064E3B),
        accentGradient = listOf(
            Color(0xFF064E3B),
            Color(0xFF10B981),
            Color(0xFFD1FAE5),
            Color(0xFF047857),
        ),
        nativeAccentHex = "#10B981",
        onSecondary = Color(0xFF050B08),
        onSecondaryVariant = Color.White,
        focusRing = Color(0xFF6EE7B7),
        focusBackground = Color(0xFF103224),
        background = Color(0xFF050B08),
        backgroundElevated = Color(0xFF0D1913),
        backgroundCard = Color(0xFF13241C),
    )

    val MidnightSapphire = ThemeColorPalette(
        secondary = Color(0xFF2F6BFF),
        secondaryVariant = Color(0xFF10235E),
        accentGradient = listOf(
            Color(0xFF10235E),
            Color(0xFF2F6BFF),
            Color(0xFF5F8DFF),
            Color(0xFF1B46B8),
        ),
        nativeAccentHex = "#9DBDFF",
        onSecondary = Color.White,
        onSecondaryVariant = Color.White,
        focusRing = Color(0xFF9DBDFF),
        focusBackground = Color(0xFF14224A),
        background = Color(0xFF06080F),
        backgroundElevated = Color(0xFF0F1422),
        backgroundCard = Color(0xFF161D31),
    )

    val AmethystNoir = ThemeColorPalette(
        secondary = Color(0xFF8B3DFF),
        secondaryVariant = Color(0xFF3B1468),
        accentGradient = listOf(
            Color(0xFF3B1468),
            Color(0xFF8B3DFF),
            Color(0xFFA66DFF),
            Color(0xFF5F21B8),
        ),
        nativeAccentHex = "#CFAAFF",
        onSecondary = Color.White,
        onSecondaryVariant = Color.White,
        focusRing = Color(0xFFCFAAFF),
        focusBackground = Color(0xFF2A1748),
        background = Color(0xFF0A0710),
        backgroundElevated = Color(0xFF161020),
        backgroundCard = Color(0xFF20172F),
    )

    val RoseTitanium = ThemeColorPalette(
        secondary = Color(0xFFE0A1A0),
        secondaryVariant = Color(0xFF6B3A40),
        accentGradient = listOf(
            Color(0xFF6B3A40),
            Color(0xFFE0A1A0),
            Color(0xFFFFEDE8),
            Color(0xFFB06A6C),
        ),
        nativeAccentHex = "#FFCFC8",
        onSecondary = Color(0xFF120A0A),
        onSecondaryVariant = Color.White,
        focusRing = Color(0xFFFFCFC8),
        focusBackground = Color(0xFF3A2023),
        background = Color(0xFF0D0909),
        backgroundElevated = Color(0xFF1A1213),
        backgroundCard = Color(0xFF26191B),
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
        AppTheme.LIQUID_CHROME -> LiquidChrome
        AppTheme.CRIMSON_CARBON -> CrimsonCarbon
        AppTheme.RACING_EMERALD -> RacingEmerald
        AppTheme.MIDNIGHT_SAPPHIRE -> MidnightSapphire
        AppTheme.AMETHYST_NOIR -> AmethystNoir
        AppTheme.ROSE_TITANIUM -> RoseTitanium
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
