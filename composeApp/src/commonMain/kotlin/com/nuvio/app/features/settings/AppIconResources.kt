package com.nuvio.app.features.settings

import com.nuvio.app.core.ui.AppTheme
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

internal val AppIconOption.labelResource: StringResource
    get() = when (this) {
        AppIconOption.ORIGINAL -> Res.string.settings_appearance_app_icon_original
        AppIconOption.GOLD -> Res.string.settings_appearance_app_icon_gold
        AppIconOption.ARCTIC_BLUE -> Res.string.settings_appearance_app_icon_arctic_blue
        AppIconOption.EMERALD -> Res.string.settings_appearance_app_icon_emerald
        AppIconOption.ROSE_GOLD -> Res.string.settings_appearance_app_icon_rose_gold
        AppIconOption.COPPER -> Res.string.settings_appearance_app_icon_copper
        AppIconOption.GRAPHITE -> Res.string.settings_appearance_app_icon_graphite
        AppIconOption.BAUHAUS_PRIMARY -> Res.string.settings_appearance_app_icon_bauhaus_primary
        AppIconOption.POP_ART -> Res.string.settings_appearance_app_icon_pop_art
        AppIconOption.SWISS_GRID -> Res.string.settings_appearance_app_icon_swiss_grid
        AppIconOption.MONOLITH_DUO -> Res.string.settings_appearance_app_icon_monolith_duo
        AppIconOption.MEMPHIS_VECTOR -> Res.string.settings_appearance_app_icon_memphis_vector
        AppIconOption.PUFFY_CLAY -> Res.string.settings_appearance_app_icon_puffy_clay
        AppIconOption.TOON_STICKER -> Res.string.settings_appearance_app_icon_toon_sticker
        AppIconOption.VIP_TICKET -> Res.string.settings_appearance_app_icon_vip_ticket
        AppIconOption.STAINED_GLASS -> Res.string.settings_appearance_app_icon_stained_glass
        AppIconOption.PAPER_FOLD -> Res.string.settings_appearance_app_icon_paper_fold
    }

internal val AppIconOption.previewResource: DrawableResource
    get() = when (this) {
        AppIconOption.ORIGINAL -> Res.drawable.app_icon_original
        AppIconOption.GOLD -> Res.drawable.app_icon_gold
        AppIconOption.ARCTIC_BLUE -> Res.drawable.app_icon_arctic_blue
        AppIconOption.EMERALD -> Res.drawable.app_icon_emerald
        AppIconOption.ROSE_GOLD -> Res.drawable.app_icon_rose_gold
        AppIconOption.COPPER -> Res.drawable.app_icon_copper
        AppIconOption.GRAPHITE -> Res.drawable.app_icon_graphite
        AppIconOption.BAUHAUS_PRIMARY -> Res.drawable.app_icon_bauhaus_primary
        AppIconOption.POP_ART -> Res.drawable.app_icon_pop_art
        AppIconOption.SWISS_GRID -> Res.drawable.app_icon_swiss_grid
        AppIconOption.MONOLITH_DUO -> Res.drawable.app_icon_monolith_duo
        AppIconOption.MEMPHIS_VECTOR -> Res.drawable.app_icon_memphis_vector
        AppIconOption.PUFFY_CLAY -> Res.drawable.app_icon_puffy_clay
        AppIconOption.TOON_STICKER -> Res.drawable.app_icon_toon_sticker
        AppIconOption.VIP_TICKET -> Res.drawable.app_icon_vip_ticket
        AppIconOption.STAINED_GLASS -> Res.drawable.app_icon_stained_glass
        AppIconOption.PAPER_FOLD -> Res.drawable.app_icon_paper_fold
    }

internal val AppIconOption.wordmarkResource: DrawableResource
    get() = when (this) {
        AppIconOption.ORIGINAL -> Res.drawable.app_logo_wordmark_original
        AppIconOption.GOLD -> Res.drawable.app_logo_wordmark_gold
        AppIconOption.ARCTIC_BLUE -> Res.drawable.app_logo_wordmark_arctic_blue
        AppIconOption.EMERALD -> Res.drawable.app_logo_wordmark_emerald
        AppIconOption.ROSE_GOLD -> Res.drawable.app_logo_wordmark_rose_gold
        AppIconOption.COPPER -> Res.drawable.app_logo_wordmark_copper
        AppIconOption.GRAPHITE -> Res.drawable.app_logo_wordmark_graphite
        AppIconOption.BAUHAUS_PRIMARY -> Res.drawable.app_logo_wordmark_bauhaus_primary
        AppIconOption.POP_ART -> Res.drawable.app_logo_wordmark_pop_art
        AppIconOption.SWISS_GRID -> Res.drawable.app_logo_wordmark_swiss_grid
        AppIconOption.MONOLITH_DUO -> Res.drawable.app_logo_wordmark_monolith_duo
        AppIconOption.MEMPHIS_VECTOR -> Res.drawable.app_logo_wordmark_memphis_vector
        AppIconOption.PUFFY_CLAY -> Res.drawable.app_logo_wordmark_puffy_clay
        AppIconOption.TOON_STICKER -> Res.drawable.app_logo_wordmark_toon_sticker
        AppIconOption.VIP_TICKET -> Res.drawable.app_logo_wordmark_vip_ticket
        AppIconOption.STAINED_GLASS -> Res.drawable.app_logo_wordmark_stained_glass
        AppIconOption.PAPER_FOLD -> Res.drawable.app_logo_wordmark_paper_fold
    }

internal fun AppTheme.wordmarkResource(fallback: AppIconOption): DrawableResource =
    when (this) {
        AppTheme.GOLD -> AppIconOption.GOLD.wordmarkResource
        AppTheme.JADE -> AppIconOption.EMERALD.wordmarkResource
        AppTheme.ROSE_GOLD -> AppIconOption.ROSE_GOLD.wordmarkResource
        AppTheme.ARCTIC_BLUE -> AppIconOption.ARCTIC_BLUE.wordmarkResource
        AppTheme.GRAPHITE -> AppIconOption.GRAPHITE.wordmarkResource
        else -> fallback.wordmarkResource
    }
