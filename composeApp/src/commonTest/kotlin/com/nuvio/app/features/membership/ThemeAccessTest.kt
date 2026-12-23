package com.nuvio.app.features.membership

import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.core.ui.CustomThemeColors
import com.nuvio.app.core.ui.isGradientTheme
import com.nuvio.app.core.ui.isKineticTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThemeAccessTest {
    @Test
    fun memberWithoutSavedThemeDefaultsToGold() {
        val entitlements = CosmeticEntitlements(setOf(CosmeticEntitlement.GOLD_THEME))

        assertEquals(AppTheme.GOLD, resolveAppTheme(null, entitlements))
    }

    @Test
    fun unavailableSupporterThemeFallsBackToWhite() {
        assertEquals(
            AppTheme.WHITE,
            resolveAppTheme(AppTheme.JADE, CosmeticEntitlements.None),
        )
    }

    @Test
    fun availableThemesKeepStandardThemesAndEntitledSupporterThemes() {
        val entitlements = CosmeticEntitlements(setOf(CosmeticEntitlement.ROSE_GOLD_THEME))
        val themes = availableAppThemes(entitlements)

        assertEquals(AppTheme.ROSE_GOLD, themes.first())
        assertTrue(AppTheme.WHITE in themes)
        val newThemes = listOf(
            AppTheme.COPPER_EMBER, AppTheme.CHAMPAGNE, AppTheme.SCARLET_CINEMA,
            AppTheme.GLACIER, AppTheme.COBALT, AppTheme.ABYSSAL_TEAL,
            AppTheme.CYBER_CYAN, AppTheme.LAVENDER_HAZE, AppTheme.SAKURA, AppTheme.MATCHA,
        )
        newThemes.forEach { theme ->
            assertTrue(theme in themes)
            assertTrue(theme.isGradientTheme)
        }
        assertTrue(AppTheme.GOLD !in themes)
    }

    @Test
    fun customThemesAreAvailableWithoutMembership() {
        val themes = availableAppThemes(CosmeticEntitlements.None)

        assertEquals(AppTheme.CUSTOM, themes.first())
        assertEquals(AppTheme.CUSTOM, resolveAppTheme(AppTheme.CUSTOM, CosmeticEntitlements.None))
        assertEquals(AppTheme.WHITE, resolveAppTheme(null, CosmeticEntitlements.None))
    }

    @Test
    fun savedGradientUsesItsMainColorAfterMembershipLossAndReturnsOnRenewal() {
        val saved = CustomThemeColors(0x112233, 0x445566, 0x778899)

        assertEquals(CustomThemeColors.solid(0x445566), resolveCustomThemeColors(saved, null))
        assertEquals(saved, resolveCustomThemeColors(saved, MemberTier.SUPPORTER))
        assertEquals("#112233,#445566,#778899", saved.encode())
    }

    @Test
    fun bothMemberTiersKeepAllGradientStops() {
        val colors = CustomThemeColors(0xFF0000, 0x00FF00, 0x0000FF)

        MemberTier.entries.forEach { tier ->
            assertEquals(colors, resolveCustomThemeColors(colors, tier))
        }
    }

    @Test
    fun solidColorsStayTheSameAcrossMembershipChanges() {
        val colors = CustomThemeColors.solid(0x123456)

        (listOf(null) + MemberTier.entries).forEach { tier ->
            assertEquals(colors, resolveCustomThemeColors(colors, tier))
        }
    }

    @Test
    fun customThemeFollowsEntitledPresetsAndPrecedesStandardThemes() {
        val themes = availableAppThemes(
            CosmeticEntitlements(setOf(CosmeticEntitlement.GOLD_THEME)),
        )

        assertEquals(listOf(AppTheme.GOLD, AppTheme.CUSTOM, AppTheme.WHITE), themes.take(3))
        assertEquals(themes.size, themes.distinct().size)
    }

    @Test
    fun kineticEditionsAreSelectableGradientThemesSeparatedFromStandardThemes() {
        val expectedKinetic = listOf(
            AppTheme.LIQUID_CHROME,
            AppTheme.CRIMSON_CARBON,
            AppTheme.RACING_EMERALD,
            AppTheme.MIDNIGHT_SAPPHIRE,
            AppTheme.AMETHYST_NOIR,
            AppTheme.ROSE_TITANIUM,
        )
        val standard = availableStandardAppThemes(CosmeticEntitlements.None)
        val allAvailable = availableAppThemes(CosmeticEntitlements.None)

        assertEquals(expectedKinetic, kineticAppThemes)
        expectedKinetic.forEach { theme ->
            assertTrue(theme.isKineticTheme)
            assertTrue(theme.isGradientTheme)
            assertFalse(theme in standard)
            assertTrue(theme in allAvailable)
            assertEquals(theme, resolveAppTheme(theme, CosmeticEntitlements.None))
        }
    }
}
