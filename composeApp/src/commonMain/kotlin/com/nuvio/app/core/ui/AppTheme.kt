package com.nuvio.app.core.ui

import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.theme_white
import nuvio.composeapp.generated.resources.theme_gold
import nuvio.composeapp.generated.resources.theme_jade
import nuvio.composeapp.generated.resources.theme_rose_gold
import nuvio.composeapp.generated.resources.theme_arctic_blue
import nuvio.composeapp.generated.resources.theme_graphite
import nuvio.composeapp.generated.resources.theme_custom
import nuvio.composeapp.generated.resources.theme_sunset
import nuvio.composeapp.generated.resources.theme_amethyst
import nuvio.composeapp.generated.resources.theme_aurora_veil
import nuvio.composeapp.generated.resources.theme_velvet_eclipse
import nuvio.composeapp.generated.resources.theme_midnight_tide
import nuvio.composeapp.generated.resources.theme_nordic_pine
import nuvio.composeapp.generated.resources.theme_smoked_merlot
import nuvio.composeapp.generated.resources.theme_copper_ember
import nuvio.composeapp.generated.resources.theme_champagne
import nuvio.composeapp.generated.resources.theme_scarlet_cinema
import nuvio.composeapp.generated.resources.theme_glacier
import nuvio.composeapp.generated.resources.theme_cobalt
import nuvio.composeapp.generated.resources.theme_abyssal_teal
import nuvio.composeapp.generated.resources.theme_cyber_cyan
import nuvio.composeapp.generated.resources.theme_lavender_haze
import nuvio.composeapp.generated.resources.theme_sakura
import nuvio.composeapp.generated.resources.theme_matcha
import org.jetbrains.compose.resources.StringResource

enum class AppTheme {
    GOLD,
    JADE,
    ROSE_GOLD,
    ARCTIC_BLUE,
    GRAPHITE,
    CUSTOM,
    WHITE,
    SUNSET,
    AMETHYST,
    AURORA_VEIL,
    VELVET_ECLIPSE,
    MIDNIGHT_TIDE,
    NORDIC_PINE,
    SMOKED_MERLOT,
    COPPER_EMBER,
    CHAMPAGNE,
    SCARLET_CINEMA,
    GLACIER,
    COBALT,
    ABYSSAL_TEAL,
    CYBER_CYAN,
    LAVENDER_HAZE,
    SAKURA,
    MATCHA,
}

val AppTheme.isGradientTheme: Boolean
    get() = when (this) {
        AppTheme.SUNSET,
        AppTheme.AMETHYST,
        AppTheme.AURORA_VEIL,
        AppTheme.VELVET_ECLIPSE,
        AppTheme.MIDNIGHT_TIDE,
        AppTheme.NORDIC_PINE,
        AppTheme.SMOKED_MERLOT,
        AppTheme.COPPER_EMBER,
        AppTheme.CHAMPAGNE,
        AppTheme.SCARLET_CINEMA,
        AppTheme.GLACIER,
        AppTheme.COBALT,
        AppTheme.ABYSSAL_TEAL,
        AppTheme.CYBER_CYAN,
        AppTheme.LAVENDER_HAZE,
        AppTheme.SAKURA,
        AppTheme.MATCHA -> true
        else -> false
    }

val AppTheme.labelRes: StringResource
    get() = when (this) {
        AppTheme.GOLD -> Res.string.theme_gold
        AppTheme.JADE -> Res.string.theme_jade
        AppTheme.ROSE_GOLD -> Res.string.theme_rose_gold
        AppTheme.ARCTIC_BLUE -> Res.string.theme_arctic_blue
        AppTheme.GRAPHITE -> Res.string.theme_graphite
        AppTheme.CUSTOM -> Res.string.theme_custom
        AppTheme.WHITE -> Res.string.theme_white
        AppTheme.SUNSET -> Res.string.theme_sunset
        AppTheme.AMETHYST -> Res.string.theme_amethyst
        AppTheme.AURORA_VEIL -> Res.string.theme_aurora_veil
        AppTheme.VELVET_ECLIPSE -> Res.string.theme_velvet_eclipse
        AppTheme.MIDNIGHT_TIDE -> Res.string.theme_midnight_tide
        AppTheme.NORDIC_PINE -> Res.string.theme_nordic_pine
        AppTheme.SMOKED_MERLOT -> Res.string.theme_smoked_merlot
        AppTheme.COPPER_EMBER -> Res.string.theme_copper_ember
        AppTheme.CHAMPAGNE -> Res.string.theme_champagne
        AppTheme.SCARLET_CINEMA -> Res.string.theme_scarlet_cinema
        AppTheme.GLACIER -> Res.string.theme_glacier
        AppTheme.COBALT -> Res.string.theme_cobalt
        AppTheme.ABYSSAL_TEAL -> Res.string.theme_abyssal_teal
        AppTheme.CYBER_CYAN -> Res.string.theme_cyber_cyan
        AppTheme.LAVENDER_HAZE -> Res.string.theme_lavender_haze
        AppTheme.SAKURA -> Res.string.theme_sakura
        AppTheme.MATCHA -> Res.string.theme_matcha
    }
