package com.nuvio.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.rememberLottiePainter
import com.nuvio.app.features.settings.AppIconOption
import kotlinx.coroutines.flow.first
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.app_brand_name
import nuvio.composeapp.generated.resources.launch_symbol
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private const val LaunchAnimationFadeInMs = 200

internal val LocalLaunchAnimationLoading = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

internal val LocalLaunchIcon = staticCompositionLocalOf { AppIconOption.ORIGINAL }

@Composable
internal fun LaunchAnimation(onFinished: () -> Unit) {
    val currentOnFinished by rememberUpdatedState(onFinished)
    val icon = LocalLaunchIcon.current
    val result = rememberLottieComposition(cache = null) {
        val json = when (val palette = icon.customSplashPalette()) {
            null -> {
                val path = if (icon == AppIconOption.ORIGINAL) {
                    "files/splash.json"
                } else {
                    "files/splash_${icon.key}.json"
                }
                Res.readBytes(path).decodeToString()
            }
            else -> recolorSplashJson(
                baseJson = Res.readBytes("files/splash.json").decodeToString(),
                palette = palette,
            )
        }
        LottieCompositionSpec.JsonString(json)
    }
    val setLoading = LocalLaunchAnimationLoading.current
    if (setLoading != null && !result.isComplete) {
        DisposableEffect(setLoading) {
            setLoading(true)
            onDispose { setLoading(false) }
        }
    }
    val progress = remember { Animatable(0f) }
    val entrance = remember { Animatable(if (isIos) 0f else 1f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(result.isComplete, lifecycle) {
        if (!result.isComplete) return@LaunchedEffect
        result.value?.let { animation ->
            lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            withFrameNanos { }
            if (isIos) {
                entrance.animateTo(1f, tween(LaunchAnimationFadeInMs, easing = LinearEasing))
            }
            progress.animateTo(1f, tween(animation.duration.inWholeMilliseconds.toInt(), easing = LinearEasing))
        }
        currentOnFinished()
    }

    val composition = result.value
    if (composition != null) {
        Image(
            painter = rememberLottiePainter(composition, progress = { progress.value }),
            contentDescription = stringResource(Res.string.app_brand_name),
            modifier = Modifier
                .size(220.dp)
                .graphicsLayer { alpha = entrance.value },
        )
    } else if (icon == AppIconOption.ORIGINAL) {
        Image(
            painter = painterResource(Res.drawable.launch_symbol),
            contentDescription = stringResource(Res.string.app_brand_name),
            modifier = Modifier
                .size(220.dp)
                .graphicsLayer { alpha = entrance.value },
        )
    } else {
        Box(modifier = Modifier.size(220.dp))
    }
}

private data class LaunchSplashPalette(
    val indigoStart: Int,
    val indigoEnd: Int,
    val irisStart: Int,
    val irisEnd: Int,
    val aquaStart: Int,
    val aquaEnd: Int,
)

private fun AppIconOption.customSplashPalette(): LaunchSplashPalette? = when (this) {
    AppIconOption.ORIGINAL,
    AppIconOption.GOLD,
    AppIconOption.ARCTIC_BLUE,
    AppIconOption.EMERALD,
    AppIconOption.ROSE_GOLD,
    AppIconOption.COPPER,
    AppIconOption.GRAPHITE,
    -> null

    AppIconOption.BAUHAUS_PRIMARY -> LaunchSplashPalette(
        indigoStart = 0x1848D8, indigoEnd = 0x2E66F2,
        irisStart = 0xE6392E, irisEnd = 0xFF5C4D,
        aquaStart = 0xF0A818, aquaEnd = 0xFFD452,
    )
    AppIconOption.POP_ART -> LaunchSplashPalette(
        indigoStart = 0xE0005A, indigoEnd = 0xFF3D8B,
        irisStart = 0x00A8E8, irisEnd = 0x4DE2FF,
        aquaStart = 0xFFD000, aquaEnd = 0xFFF066,
    )
    AppIconOption.SWISS_GRID -> LaunchSplashPalette(
        indigoStart = 0xD93800, indigoEnd = 0xFF5722,
        irisStart = 0x71717A, irisEnd = 0xA1A1AA,
        aquaStart = 0xD4D4D8, aquaEnd = 0xFFFFFF,
    )
    AppIconOption.MONOLITH_DUO -> LaunchSplashPalette(
        indigoStart = 0x334155, indigoEnd = 0x64748B,
        irisStart = 0x475569, irisEnd = 0x7C92A8,
        aquaStart = 0xCBD5E1, aquaEnd = 0xF8FAFC,
    )
    AppIconOption.MEMPHIS_VECTOR -> LaunchSplashPalette(
        indigoStart = 0x10D98E, indigoEnd = 0x6BF7C3,
        irisStart = 0xF44369, irisEnd = 0xFF7A96,
        aquaStart = 0xFF9F1C, aquaEnd = 0xFFD166,
    )
    AppIconOption.PUFFY_CLAY -> LaunchSplashPalette(
        indigoStart = 0xF4A27E, indigoEnd = 0xFFD2B8,
        irisStart = 0xF7C5CC, irisEnd = 0xFFF0F2,
        aquaStart = 0xF0DE8C, aquaEnd = 0xFFF4B8,
    )
    AppIconOption.TOON_STICKER -> LaunchSplashPalette(
        indigoStart = 0xE69F00, indigoEnd = 0xFFD147,
        irisStart = 0x00B4D8, irisEnd = 0x6BE5FA,
        aquaStart = 0xF0C828, aquaEnd = 0xFFE96B,
    )
    AppIconOption.VIP_TICKET -> LaunchSplashPalette(
        indigoStart = 0x9E7818, indigoEnd = 0xE0B22C,
        irisStart = 0xE8C038, irisEnd = 0xFFE580,
        aquaStart = 0xF5D25B, aquaEnd = 0xFFF2B2,
    )
    AppIconOption.STAINED_GLASS -> LaunchSplashPalette(
        indigoStart = 0x234EB8, indigoEnd = 0x4A80F0,
        irisStart = 0xC87E10, irisEnd = 0xF5B73B,
        aquaStart = 0x1496AE, aquaEnd = 0x4DD8E8,
    )
    AppIconOption.PAPER_FOLD -> LaunchSplashPalette(
        indigoStart = 0x1EA8E6, indigoEnd = 0x6BE0FF,
        irisStart = 0x1EC888, irisEnd = 0x6FF2BE,
        aquaStart = 0xD8E6EE, aquaEnd = 0xFFFFFF,
    )
}

private const val SplashGradientIndigo =
    "0,0.0627,0.4549,0.7451,0.2,0.1255,0.4275,0.7882,0.4,0.2039,0.4078,0.8275,0.6,0.298,0.3725,0.8549,0.8,0.3961,0.3686,0.8902,1,0.4824,0.3529,0.902"
private const val SplashGradientIris =
    "0,0.4275,0.3569,0.8471,0.2,0.4627,0.2824,0.8275,0.4,0.5765,0.3059,0.8902,0.6,0.6784,0.302,0.949,0.8,0.7176,0.302,0.9608,1,0.8588,0.3922,0.8157"
private const val SplashGradientAqua =
    "0,0.149,0.6667,0.8431,0.2,0.1882,0.7216,0.8667,0.4,0.2235,0.7765,0.8902,0.6,0.2627,0.8275,0.9137,0.8,0.298,0.8824,0.9412,1,0.3333,0.9373,0.9686"
private const val SplashGradientUpperFold =
    "0,0.0627,0.4588,0.7412,0.5,0.1098,0.6157,0.8157,1,0.1529,0.7333,0.8706"
private const val SplashGradientLowerFold =
    "0,0.2863,0.2941,0.7176,0.5,0.3922,0.2627,0.7255,1,0.498,0.2471,0.7686"

private fun recolorSplashJson(baseJson: String, palette: LaunchSplashPalette): String =
    baseJson
        .replace(SplashGradientIndigo, buildLottieGradient(palette.indigoStart, palette.indigoEnd, stops = 6))
        .replace(SplashGradientIris, buildLottieGradient(palette.irisStart, palette.irisEnd, stops = 6))
        .replace(SplashGradientAqua, buildLottieGradient(palette.aquaStart, palette.aquaEnd, stops = 6))
        .replace(SplashGradientUpperFold, buildLottieGradient(palette.indigoStart, palette.aquaStart, stops = 3))
        .replace(SplashGradientLowerFold, buildLottieGradient(palette.indigoEnd, palette.irisStart, stops = 3))

private fun buildLottieGradient(startRgb: Int, endRgb: Int, stops: Int): String {
    val sr = (startRgb shr 16) and 0xFF
    val sg = (startRgb shr 8) and 0xFF
    val sb = startRgb and 0xFF
    val er = (endRgb shr 16) and 0xFF
    val eg = (endRgb shr 8) and 0xFF
    val eb = endRgb and 0xFF
    return buildString {
        for (i in 0 until stops) {
            if (i > 0) append(',')
            val t = i.toFloat() / (stops - 1).toFloat()
            val r = (sr + (er - sr) * t) / 255f
            val g = (sg + (eg - sg) * t) / 255f
            val b = (sb + (eb - sb) * t) / 255f
            append(formatLottieFloat(t))
            append(',')
            append(formatLottieFloat(r))
            append(',')
            append(formatLottieFloat(g))
            append(',')
            append(formatLottieFloat(b))
        }
    }
}

private fun formatLottieFloat(value: Float): String {
    val scaled = (value.coerceIn(0f, 1f) * 10000f).roundToInt()
    if (scaled == 0) return "0"
    if (scaled == 10000) return "1"
    val frac = scaled.toString().padStart(4, '0').trimEnd('0')
    return "0.$frac"
}
