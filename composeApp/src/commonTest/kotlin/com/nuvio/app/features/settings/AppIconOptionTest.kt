package com.nuvio.app.features.settings

import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.isIos
import kotlin.test.Test
import kotlin.test.assertEquals
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.app_icon_aurora
import nuvio.composeapp.generated.resources.app_icon_diamond
import nuvio.composeapp.generated.resources.app_icon_universe_2021_flow
import nuvio.composeapp.generated.resources.app_logo_wordmark_aurora
import nuvio.composeapp.generated.resources.app_logo_wordmark_diamond
import nuvio.composeapp.generated.resources.app_logo_wordmark_gold
import nuvio.composeapp.generated.resources.app_logo_wordmark_universe_2021_flow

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
        assertEquals(13, AppIconOption.entries.size)
        assertEquals(if (isIos) 13 else 6, AppIconOption.entries.count { it.isAvailableOnCurrentPlatform })
    }

    @Test
    fun newIconsUseTheirIosNamesAndMatchingResources() {
        val options = listOf(
            Triple(
                AppIconOption.UNIVERSE_2021_FLOW,
                "AppIconUniverse2021Flow",
                Res.drawable.app_icon_universe_2021_flow,
            ),
            Triple(AppIconOption.DIAMOND, "AppIconDiamond", Res.drawable.app_icon_diamond),
            Triple(AppIconOption.AURORA, "AppIconAurora", Res.drawable.app_icon_aurora),
        )
        options.forEach { (option, platformName, previewResource) ->
            assertEquals(platformName, option.platformName)
            assertEquals(previewResource, option.previewResource)
            assertEquals(true, option.wordmarkFollowsSelection)
            assertEquals(isIos, option.isAvailableOnCurrentPlatform)
        }
        assertEquals(
            Res.drawable.app_logo_wordmark_universe_2021_flow,
            AppIconOption.UNIVERSE_2021_FLOW.wordmarkResource,
        )
        assertEquals(Res.drawable.app_logo_wordmark_diamond, AppIconOption.DIAMOND.wordmarkResource)
        assertEquals(Res.drawable.app_logo_wordmark_aurora, AppIconOption.AURORA.wordmarkResource)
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
