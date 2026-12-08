package com.nuvio.app.features.settings

import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.isIos
import kotlin.test.Test
import kotlin.test.assertEquals
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.app_icon_bauhaus_primary
import nuvio.composeapp.generated.resources.app_icon_memphis_vector
import nuvio.composeapp.generated.resources.app_icon_monolith_duo
import nuvio.composeapp.generated.resources.app_icon_pop_art
import nuvio.composeapp.generated.resources.app_icon_swiss_grid
import nuvio.composeapp.generated.resources.app_logo_wordmark_bauhaus_primary
import nuvio.composeapp.generated.resources.app_logo_wordmark_gold
import nuvio.composeapp.generated.resources.app_logo_wordmark_memphis_vector
import nuvio.composeapp.generated.resources.app_logo_wordmark_monolith_duo
import nuvio.composeapp.generated.resources.app_logo_wordmark_pop_art
import nuvio.composeapp.generated.resources.app_logo_wordmark_swiss_grid

class AppIconOptionTest {
    @Test
    fun primaryIconUsesPlatformDefault() {
        assertEquals(null, AppIconOption.ORIGINAL.platformName)
        assertEquals(AppIconOption.ORIGINAL, AppIconOption.fromPlatformName(null))
    }

    @Test
    fun alternateIconNamesRoundTrip() {
        AppIconOption.entries.filter { it != AppIconOption.ORIGINAL && it.isAvailableOnCurrentPlatform }.forEach { icon ->
            assertEquals(icon, AppIconOption.fromPlatformName(icon.platformName))
        }
    }

    @Test
    fun iconCatalogueContainsAllOptionsAndFiltersByPlatform() {
        assertEquals(12, AppIconOption.entries.size)
        assertEquals(if (isIos) 12 else 7, AppIconOption.entries.count { it.isAvailableOnCurrentPlatform })
    }

    @Test
    fun newIconsUseTheirIosNamesAndMatchingResources() {
        val options = listOf(
            Triple(AppIconOption.BAUHAUS_PRIMARY, "AppIconBauhausPrimary", Res.drawable.app_icon_bauhaus_primary),
            Triple(AppIconOption.POP_ART, "AppIconPopArt", Res.drawable.app_icon_pop_art),
            Triple(AppIconOption.SWISS_GRID, "AppIconSwissGrid", Res.drawable.app_icon_swiss_grid),
            Triple(AppIconOption.MONOLITH_DUO, "AppIconMonolithDuo", Res.drawable.app_icon_monolith_duo),
            Triple(AppIconOption.MEMPHIS_VECTOR, "AppIconMemphisVector", Res.drawable.app_icon_memphis_vector),
        )
        options.forEach { (option, platformName, previewResource) ->
            assertEquals(platformName, option.platformName)
            assertEquals(previewResource, option.previewResource)
            assertEquals(true, option.wordmarkFollowsSelection)
            assertEquals(isIos, option.isAvailableOnCurrentPlatform)
        }
        assertEquals(Res.drawable.app_logo_wordmark_bauhaus_primary, AppIconOption.BAUHAUS_PRIMARY.wordmarkResource)
        assertEquals(Res.drawable.app_logo_wordmark_pop_art, AppIconOption.POP_ART.wordmarkResource)
        assertEquals(Res.drawable.app_logo_wordmark_swiss_grid, AppIconOption.SWISS_GRID.wordmarkResource)
        assertEquals(Res.drawable.app_logo_wordmark_monolith_duo, AppIconOption.MONOLITH_DUO.wordmarkResource)
        assertEquals(Res.drawable.app_logo_wordmark_memphis_vector, AppIconOption.MEMPHIS_VECTOR.wordmarkResource)
    }

    @Test
    fun unknownIconFallsBackToOriginal() {
        assertEquals(AppIconOption.ORIGINAL, AppIconOption.fromPlatformName("UnknownIcon"))
    }

    @Test
    fun goldThemeUsesGoldWordmark() {
        assertEquals(
            Res.drawable.app_logo_wordmark_gold,
            AppTheme.GOLD.wordmarkResource(AppIconOption.COPPER),
        )
    }
}
