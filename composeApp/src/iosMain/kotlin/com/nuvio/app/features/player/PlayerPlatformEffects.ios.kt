package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.outputVolume
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSNotificationCenter
import platform.MediaPlayer.MPVolumeView
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIControlEventValueChanged
import platform.UIKit.UIDevice
import platform.UIKit.UIUserInterfaceIdiomPhone
import platform.UIKit.UIScreen
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.UISlider

private const val playerPictureInPictureDidStartNotification = "NuvioPlayerPictureInPictureDidStart"
private const val playerPictureInPictureDidStopNotification = "NuvioPlayerPictureInPictureDidStop"

private const val lockPlayerToLandscapeNotification = "NuvioPlayerLockLandscape"
private const val unlockPlayerOrientationNotification = "NuvioPlayerUnlockOrientation"
private const val preferPlayerPortraitNotification = "NuvioPlayerPreferPortrait"
private const val preferPlayerLandscapeNotification = "NuvioPlayerPreferLandscape"
private var playerLandscapeLockCount = 0

@Composable
actual fun LockPlayerToLandscape() {
    DisposableEffect(Unit) {
        playerLandscapeLockCount += 1
        if (playerLandscapeLockCount == 1) {
            NSNotificationCenter.defaultCenter.postNotificationName(
                lockPlayerToLandscapeNotification,
                null,
            )
        }

        onDispose {
            playerLandscapeLockCount -= 1
            if (playerLandscapeLockCount == 0) {
                PlayerOrientationPreference.reset()
                NSNotificationCenter.defaultCenter.postNotificationName(
                    unlockPlayerOrientationNotification,
                    null,
                )
            }
        }
    }
    val portrait by PlayerOrientationPreference.portrait.collectAsState()
    LaunchedEffect(portrait) {
        NSNotificationCenter.defaultCenter.postNotificationName(
            if (portrait) preferPlayerPortraitNotification else preferPlayerLandscapeNotification,
            null,
        )
    }
}

@Composable
actual fun rememberPlayerOrientationToggleSupported(): Boolean =
    remember { UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPhone }

@Composable
actual fun FullscreenPlayerDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            usePlatformInsets = false,
            useSoftwareKeyboardInset = false,
        ),
        content = content,
    )
}

@Composable
actual fun HidePlayerSystemBars() = Unit

@Composable
actual fun EnterImmersivePlayerMode(keepScreenAwake: Boolean) {
    SideEffect {
        UIApplication.sharedApplication.setIdleTimerDisabled(keepScreenAwake)
    }

    DisposableEffect(Unit) {
        onDispose {
            UIApplication.sharedApplication.setIdleTimerDisabled(false)
        }
    }
}

@Composable
actual fun ManagePlayerPictureInPicture(
    isPlaying: Boolean,
    videoSize: IntSize,
) = Unit

@Composable
actual fun rememberIsInPictureInPicture(): Boolean = false

// The iOS player has no audio delay control yet.
@Composable
internal actual fun rememberAudioOutputKey(enabled: Boolean): String? = null

@Composable
internal actual fun rememberPlatformPlayerGestureController(): PlayerGestureController? {
    val controller = remember { IOSPlayerGestureController() }

    DisposableEffect(controller) {
        // La luminosità è globale: va restituita appena l'app perde il foreground
        // (Apple QA1751), altrimenti resta alzata su Home e PiP, dove il player non
        // viene distrutto e nessuno la ripristinerebbe.
        val resignObserver = NSNotificationCenter.defaultCenter.addObserverForName(
            name = UIApplicationWillResignActiveNotification,
            `object` = null,
            queue = null,
        ) { _ ->
            controller.restoreBrightness()
        }
        val activeObserver = NSNotificationCenter.defaultCenter.addObserverForName(
            name = UIApplicationDidBecomeActiveNotification,
            `object` = null,
            queue = null,
        ) { _ ->
            controller.reapplyBrightness()
        }
        // Su iPad il PiP può partire con l'app ancora attiva: nessun resign, quindi il
        // delegate del PiP è l'unico punto in cui restituire la luminosità.
        val pipStartObserver = NSNotificationCenter.defaultCenter.addObserverForName(
            name = playerPictureInPictureDidStartNotification,
            `object` = null,
            queue = null,
        ) { _ ->
            controller.restoreBrightness()
        }
        val pipStopObserver = NSNotificationCenter.defaultCenter.addObserverForName(
            name = playerPictureInPictureDidStopNotification,
            `object` = null,
            queue = null,
        ) { _ ->
            // Sulla Home il PiP si chiude con l'app in background: riaccendere lo schermo
            // lì sarebbe di nuovo il problema iniziale.
            if (UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive) {
                controller.reapplyBrightness()
            }
        }

        onDispose {
            NSNotificationCenter.defaultCenter.removeObserver(resignObserver)
            NSNotificationCenter.defaultCenter.removeObserver(activeObserver)
            NSNotificationCenter.defaultCenter.removeObserver(pipStartObserver)
            NSNotificationCenter.defaultCenter.removeObserver(pipStopObserver)
            controller.restoreBrightness()
            controller.release()
        }
    }

    return controller
}

private const val volumeViewDetachDelayMs = 1_500L

@OptIn(ExperimentalForeignApi::class)
private class IOSPlayerGestureController : PlayerGestureController {
    private val scope = MainScope()

    // iOS leaves out its own volume bar only while a volume view that is not hidden is in a window,
    // so this one sits outside the visible area during a swipe. The volume buttons keep the iOS bar.
    private val volumeView = MPVolumeView().apply {
        setFrame(CGRectMake(-2_000.0, -2_000.0, 100.0, 40.0))
        alpha = 0.01
        userInteractionEnabled = false
    }
    private var volumeGestureActive = false
    private var detachVolumeViewJob: Job? = null
    private var originalBrightness: Pair<UIScreen, Double>? = null
    private var lastBrightness: Double? = null

    override fun currentBrightness(): Float =
        playerScreen().brightness.toFloat().coerceIn(0f, 1f)

    override fun setBrightness(level: Float): Float {
        val target = level.coerceIn(0f, 1f)
        val screen = playerScreen()
        if (originalBrightness == null) {
            originalBrightness = screen to screen.brightness
        }
        lastBrightness = target.toDouble()
        screen.brightness = target.toDouble()
        return target
    }

    override fun currentVolume(): PlayerAudioLevel {
        val current = AVAudioSession.sharedInstance().outputVolume.coerceIn(0f, 1f)
        return PlayerAudioLevel(
            fraction = current,
            isMuted = current <= 0.001f,
        )
    }

    override fun setVolumeGestureActive(active: Boolean) {
        volumeGestureActive = active
        if (active) attachVolumeView() else detachVolumeViewLater()
    }

    private fun attachVolumeView() {
        detachVolumeViewJob?.cancel()
        if (volumeView.window == null) playerWindow()?.insertSubview(volumeView, atIndex = 0)
    }

    private fun detachVolumeViewLater() {
        detachVolumeViewJob?.cancel()
        detachVolumeViewJob = scope.launch {
            delay(volumeViewDetachDelayMs)
            volumeView.removeFromSuperview()
        }
    }

    fun release() {
        scope.cancel()
        volumeView.removeFromSuperview()
    }

    override fun setVolume(level: Float): PlayerAudioLevel {
        attachVolumeView()
        if (!volumeGestureActive) detachVolumeViewLater()
        val target = level.coerceIn(0f, 1f)
        val slider = volumeView.subviews.filterIsInstance<UISlider>().firstOrNull()
            ?: return currentVolume()
        slider.value = target
        slider.sendActionsForControlEvents(UIControlEventValueChanged)
        return PlayerAudioLevel(
            fraction = target,
            isMuted = target <= 0.001f,
        )
    }

    fun restoreBrightness() {
        val (screen, original) = originalBrightness ?: return
        originalBrightness = null
        screen.brightness = original
    }

    fun reapplyBrightness() {
        val value = lastBrightness ?: return
        val screen = playerScreen()
        if (originalBrightness == null) {
            originalBrightness = screen to screen.brightness
        }
        screen.brightness = value
    }
}

private fun playerScreen(): UIScreen = playerScene()?.screen ?: UIScreen.mainScreen

private fun playerWindow(): UIWindow? {
    val scene = playerScene() ?: return null
    return scene.keyWindow ?: scene.windows.filterIsInstance<UIWindow>().firstOrNull()
}

private fun playerScene(): UIWindowScene? {
    val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
    return scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive && it.keyWindow != null }
        ?: scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
}
