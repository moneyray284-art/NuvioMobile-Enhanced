package com.nuvio.app.features.settings

import com.nuvio.app.isIos
import com.nuvio.app.features.membership.CosmeticEntitlement

internal enum class AppIconOption(
    val key: String,
    val platformName: String?,
    val iosOnly: Boolean = false,
    val wordmarkFollowsSelection: Boolean = false,
    val entitlement: CosmeticEntitlement? = null,
) {
    ORIGINAL(
        key = "original",
        platformName = null,
    ),
    GOLD(
        key = "gold",
        platformName = "AppIconGold",
        entitlement = CosmeticEntitlement.GOLD_THEME,
    ),
    ARCTIC_BLUE(
        key = "arctic_blue",
        platformName = "AppIconArcticBlue",
    ),
    EMERALD(
        key = "emerald",
        platformName = "AppIconEmerald",
    ),
    ROSE_GOLD(
        key = "rose_gold",
        platformName = "AppIconRoseGold",
    ),
    COPPER(
        key = "copper",
        platformName = "AppIconCopper",
    ),
    GRAPHITE(
        key = "graphite",
        platformName = "AppIconGraphite",
    ),
    SUNSET(
        key = "sunset",
        platformName = "AppIconSunset",
        iosOnly = true,
    ),
    CYBER_MINT(
        key = "cyber_mint",
        platformName = "AppIconCyberMint",
        iosOnly = true,
    ),
    AMETHYST(
        key = "amethyst",
        platformName = "AppIconAmethyst",
        iosOnly = true,
    ),
    SOLAR_FLARE(
        key = "solar_flare",
        platformName = "AppIconSolarFlare",
        iosOnly = true,
    ),
    UNIVERSE_2021_FLOW(
        key = "universe_2021_flow",
        platformName = "AppIconUniverse2021Flow",
        iosOnly = true,
        wordmarkFollowsSelection = true,
    ),
    DIAMOND(
        key = "diamond",
        platformName = "AppIconDiamond",
        iosOnly = true,
        wordmarkFollowsSelection = true,
    ),
    AURORA(
        key = "aurora",
        platformName = "AppIconAurora",
        iosOnly = true,
        wordmarkFollowsSelection = true,
    ),
    ;

    val isAvailableOnCurrentPlatform: Boolean
        get() = !iosOnly || isIos

    companion object {
        fun fromPlatformName(name: String?): AppIconOption =
            entries.firstOrNull { it.platformName == name && it.isAvailableOnCurrentPlatform } ?: ORIGINAL
    }
}
