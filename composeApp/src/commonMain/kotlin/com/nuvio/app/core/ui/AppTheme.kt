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
import nuvio.composeapp.generated.resources.theme_liquid_chrome
import nuvio.composeapp.generated.resources.theme_crimson_carbon
import nuvio.composeapp.generated.resources.theme_racing_emerald
import nuvio.composeapp.generated.resources.theme_midnight_sapphire
import nuvio.composeapp.generated.resources.theme_amethyst_noir
import nuvio.composeapp.generated.resources.theme_rose_titanium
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
    LIQUID_CHROME,
    CRIMSON_CARBON,
    RACING_EMERALD,
    MIDNIGHT_SAPPHIRE,
    AMETHYST_NOIR,
    ROSE_TITANIUM,
}

val AppTheme.isKineticTheme: Boolean
    get() = when (this) {
        AppTheme.LIQUID_CHROME,
        AppTheme.CRIMSON_CARBON,
        AppTheme.RACING_EMERALD,
        AppTheme.MIDNIGHT_SAPPHIRE,
        AppTheme.AMETHYST_NOIR,
        AppTheme.ROSE_TITANIUM -> true
        else -> false
    }

val AppTheme.isGradientTheme: Boolean
    get() = when (this) {
        AppTheme.SUNSET,
        AppTheme.COPPER_EMBER,
        AppTheme.CHAMPAGNE,
        AppTheme.SCARLET_CINEMA,
        AppTheme.GLACIER,
        AppTheme.COBALT,
        AppTheme.ABYSSAL_TEAL,
        AppTheme.CYBER_CYAN,
        AppTheme.LAVENDER_HAZE,
        AppTheme.SAKURA,
        AppTheme.MATCHA,
        AppTheme.LIQUID_CHROME,
        AppTheme.CRIMSON_CARBON,
        AppTheme.RACING_EMERALD,
        AppTheme.MIDNIGHT_SAPPHIRE,
        AppTheme.AMETHYST_NOIR,
        AppTheme.ROSE_TITANIUM -> true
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
        AppTheme.LIQUID_CHROME -> Res.string.theme_liquid_chrome
        AppTheme.CRIMSON_CARBON -> Res.string.theme_crimson_carbon
        AppTheme.RACING_EMERALD -> Res.string.theme_racing_emerald
        AppTheme.MIDNIGHT_SAPPHIRE -> Res.string.theme_midnight_sapphire
        AppTheme.AMETHYST_NOIR -> Res.string.theme_amethyst_noir
        AppTheme.ROSE_TITANIUM -> Res.string.theme_rose_titanium
    }
