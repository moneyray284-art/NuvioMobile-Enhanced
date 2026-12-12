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
    BAUHAUS_PRIMARY(
        key = "bauhaus_primary",
        platformName = "AppIconBauhausPrimary",
        iosOnly = true,
        wordmarkFollowsSelection = true,
    ),
    POP_ART(
        key = "pop_art",
        platformName = "AppIconPopArt",
        iosOnly = true,
        wordmarkFollowsSelection = true,
    ),
    SWISS_GRID(
        key = "swiss_grid",
        platformName = "AppIconSwissGrid",
        iosOnly = true,
        wordmarkFollowsSelection = true,
    ),
    MONOLITH_DUO(
        key = "monolith_duo",
        platformName = "AppIconMonolithDuo",
        iosOnly = true,
        wordmarkFollowsSelection = true,
    ),
    MEMPHIS_VECTOR(
        key = "memphis_vector",
        platformName = "AppIconMemphisVector",
        iosOnly = true,
        wordmarkFollowsSelection = true,
    ),
    PUFFY_CLAY(
        key = "puffy_clay",
        platformName = "AppIconPuffyClay",
        iosOnly = true,
        wordmarkFollowsSelection = true,
    ),
    TOON_STICKER(
        key = "toon_sticker",
        platformName = "AppIconToonSticker",
        iosOnly = true,
        wordmarkFollowsSelection = true,
    ),
    VIP_TICKET(
        key = "vip_ticket",
        platformName = "AppIconVipTicket",
        iosOnly = true,
        wordmarkFollowsSelection = true,
    ),
    STAINED_GLASS(
        key = "stained_glass",
        platformName = "AppIconStainedGlass",
        iosOnly = true,
        wordmarkFollowsSelection = true,
    ),
    PAPER_FOLD(
        key = "paper_fold",
        platformName = "AppIconPaperFold",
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
