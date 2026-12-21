package com.nuvio.app.features.profiles

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.LocalVerticalBarPadding
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.NuvioToastHost
import com.nuvio.app.core.ui.glass.LocalLiquidGlassBackdrop
import com.nuvio.app.core.ui.glass.ambientLiquidGlass
import com.nuvio.app.core.ui.glass.nuvioBackdropSource
import com.nuvio.app.core.ui.glass.rememberNuvioBackdrop
import com.nuvio.app.features.settings.AppBrandWordmark
import com.nuvio.app.features.settings.SupporterBadgeIfPresent
import com.nuvio.app.isIos
import com.nuvio.app.isReducedMotionEnabled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

private val RailSlotSize = 46.dp
private val RailSlotSpacing = 8.dp
private val RailPadding = 8.dp

@Composable
fun ProfileSelectionScreen(
    onProfileSelected: (NuvioProfile, Offset) -> Unit,
    onEditProfile: (NuvioProfile) -> Unit,
    onAddProfile: () -> Unit,
    onBack: (() -> Unit)? = null,
    interactionEnabled: Boolean = true,
    activeProfileIndex: Int? = null,
    contentVisible: Boolean = true,
    reloginKey: Any = Unit,
    onSignInWithAccount: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    startupUnlockProfileIndex: Int? = null,
) {
    val profileState by ProfileRepository.state.collectAsStateWithLifecycle()
    val avatars by AvatarRepository.avatars.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val hapticFeedback = LocalHapticFeedback.current

    val greetings = remember(reloginKey) {
        profileSelectionGreetingsForHour(currentLocalHour())
    }
    var greetingIndex by remember(reloginKey, greetings) {
        mutableIntStateOf(Random.nextInt(greetings.size))
    }
    var greetingReady by remember(reloginKey, greetings) {
        mutableStateOf(false)
    }
    val greetingText = greetings[greetingIndex.coerceIn(0, greetings.lastIndex)]

    val profiles = profileState.profiles
    val initialFocusedProfileIndex = remember(profiles, activeProfileIndex, profileState.activeProfile?.profileIndex) {
        val preferred = activeProfileIndex ?: profileState.activeProfile?.profileIndex
        val match = preferred?.let { idx -> profiles.indexOfFirst { it.profileIndex == idx } } ?: -1
        if (match >= 0) match else 0
    }
    var focusedIndex by remember { mutableIntStateOf(initialFocusedProfileIndex) }
    var hasInitializedFocus by remember { mutableStateOf(false) }

    LaunchedEffect(profiles, activeProfileIndex, profileState.activeProfile?.profileIndex) {
        if (profiles.isEmpty()) {
            focusedIndex = 0
            return@LaunchedEffect
        }
        if (!hasInitializedFocus) {
            focusedIndex = initialFocusedProfileIndex.coerceIn(0, profiles.lastIndex)
            hasInitializedFocus = true
        } else if (focusedIndex !in profiles.indices) {
            focusedIndex = focusedIndex.coerceIn(0, profiles.lastIndex)
        }
    }

    val focusedProfile = profiles.getOrNull(focusedIndex)
        ?: profileState.activeProfile
        ?: profiles.firstOrNull()

    // Paired with the focused hero avatar's on-screen center at the moment of launch, so once the
    // PIN is verified the caller can still glide the transition emblem out from that exact spot.
    var pendingPinSelection by remember { mutableStateOf<Pair<NuvioProfile, Offset>?>(null) }
    var biometricAuthenticating by remember { mutableStateOf(false) }
    var launchPending by remember { mutableStateOf(false) }
    var heroAvatarCenterInWindow by remember { mutableStateOf(Offset.Zero) }

    val titleAlpha = remember { Animatable(0f) }
    val titleOffset = remember { Animatable(20f) }
    val chromeAlpha = remember { Animatable(0f) }
    // Drives the fade-out of everything below the centered wordmark once a profile is launched
    // (tap-to-center transition into AppLoadingContent).
    val contentFadeAlpha = remember { Animatable(1f) }

    val performProfileHaptic: () -> Unit = {
        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (isIos) {
            ProfileHoverHapticFeedback.perform()
        }
    }

    val onProfileLaunch: (NuvioProfile, Offset) -> Unit = onProfileLaunch@{ profile, tapCenter ->
        if (!interactionEnabled || biometricAuthenticating || launchPending) return@onProfileLaunch

        if (
            profile.profileIndex != activeProfileIndex &&
            profile.profileIndex == 1 &&
            profile.pinEnabled
        ) {
            biometricAuthenticating = true
            scope.launch {
                val result = try {
                    ProfileBiometricAuth.authenticate(profile.profileIndex, profile.userId)
                } catch (e: CancellationException) {
                    biometricAuthenticating = false
                    throw e
                } catch (_: Exception) {
                    ProfileBiometricResult.Failed
                }
                when (result) {
                    ProfileBiometricResult.Success -> {
                        biometricAuthenticating = false
                        onProfileSelected(profile, tapCenter)
                    }
                    ProfileBiometricResult.FallbackRequested,
                    ProfileBiometricResult.Invalidated,
                    ProfileBiometricResult.Unavailable,
                    ProfileBiometricResult.NotConfigured,
                    ProfileBiometricResult.Failed,
                    -> {
                        biometricAuthenticating = false
                        pendingPinSelection = profile to tapCenter
                    }
                    ProfileBiometricResult.Cancelled -> {
                        biometricAuthenticating = false
                    }
                }
            }
        } else {
            launchPending = true
            performProfileHaptic()
            scope.launch {
                delay(120)
                routeProfileSelection(
                    profile = profile,
                    isEditMode = false,
                    activeProfileIndex = activeProfileIndex,
                    onEditProfile = onEditProfile,
                    onActiveProfileSelected = { scope.launch { showAlreadyActiveProfileToast(it) } },
                    onPinRequired = { pendingPinSelection = it to tapCenter },
                    onProfileSelected = { onProfileSelected(it, tapCenter) },
                )
                launchPending = false
            }
        }
    }

    val focusProfileAt: (Int) -> Unit = { targetIndex ->
        if (interactionEnabled && targetIndex in profiles.indices && targetIndex != focusedIndex) {
            focusedIndex = targetIndex
            performProfileHaptic()
        }
    }

    val onRailItemTap: (Int) -> Unit = { index ->
        if (interactionEnabled && index in profiles.indices) {
            if (index == focusedIndex) {
                onProfileLaunch(profiles[index], heroAvatarCenterInWindow)
            } else {
                focusProfileAt(index)
            }
        }
    }

    LaunchedEffect(Unit) {
        AvatarRepository.refreshAvatars()
    }

    LaunchedEffect(reloginKey, greetings) {
        val previousIndex = ProfileStorage.loadLastSelectionGreetingIndex()
        val picked = pickNextGreetingIndex(
            poolSize = greetings.size,
            previousIndex = previousIndex,
            initialIndex = greetingIndex,
        )
        greetingIndex = picked
        greetingReady = true
        ProfileStorage.saveLastSelectionGreetingIndex(picked)
    }

    LaunchedEffect(Unit) {
        launch { titleAlpha.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
        launch { titleOffset.animateTo(0f, tween(600, easing = FastOutSlowInEasing)) }
        delay(220)
        chromeAlpha.animateTo(1f, tween(450))
    }

    LaunchedEffect(contentVisible) {
        contentFadeAlpha.animateTo(if (contentVisible) 1f else 0f, tween(180))
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val profileGlassBackdrop = rememberNuvioBackdrop()

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
    ) {
        val isTabletLayout = maxWidth >= 768.dp

        ProfileBackgroundBackdrop(
            profile = focusedProfile,
            modifier = Modifier
                .fillMaxSize()
                .nuvioBackdropSource(profileGlassBackdrop),
        )

        CompositionLocalProvider(
            LocalLiquidGlassBackdrop provides profileGlassBackdrop,
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = statusBarTop + 12.dp,
                    bottom = navBarBottom + 16.dp,
                    start = 24.dp,
                    end = 24.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar: back button sits in outer TopStart overlay; wordmark stays centered and
            // outside `contentFadeAlpha` so it remains visible during the tap->center launch.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    AppBrandWordmark(
                        modifier = Modifier
                            .height(if (isTabletLayout) 40.dp else 32.dp)
                            .graphicsLayer {
                                alpha = titleAlpha.value
                                translationY = titleOffset.value
                            },
                    )
                    SupporterBadgeIfPresent(
                        height = if (isTabletLayout) 40.dp else 32.dp,
                        modifier = Modifier.graphicsLayer {
                            alpha = titleAlpha.value
                            translationY = titleOffset.value
                        },
                    )
                }

                if (focusedProfile != null) {
                    GlassCircleIconButton(
                        icon = Icons.Rounded.Edit,
                        contentDescription = stringResource(Res.string.profile_edit_accessibility),
                        enabled = interactionEnabled,
                        onClick = { onEditProfile(focusedProfile) },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .graphicsLayer { alpha = chromeAlpha.value * contentFadeAlpha.value },
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .graphicsLayer { alpha = contentFadeAlpha.value },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val soloPhone = !isTabletLayout && profiles.size <= 1
                val centerHeader = isTabletLayout || soloPhone

                Spacer(modifier = Modifier.height(if (isTabletLayout) 18.dp else 22.dp))

                CascadingGreetingHeader(
                    greetingText = greetingText,
                    subtitleText = stringResource(Res.string.profile_who_is_watching),
                    reloginKey = reloginKey,
                    ready = greetingReady,
                    centered = centerHeader,
                )

                if (isTabletLayout) {
                    // Adaptive tablet layout: centered side-by-side Hero + horizontal glass dock
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (focusedProfile != null) {
                            TabletProfileHero(
                                profile = focusedProfile,
                                avatars = avatars,
                                enabled = interactionEnabled,
                                onAvatarPositioned = { heroAvatarCenterInWindow = it },
                                onContinue = { onProfileLaunch(focusedProfile, heroAvatarCenterInWindow) },
                            )
                        } else if (profiles.isEmpty()) {
                            EmptyProfilesAddButton(
                                enabled = interactionEnabled,
                                onClick = onAddProfile,
                            )
                        }
                    }

                    if (profiles.size > 1 || (profiles.isNotEmpty() && profiles.size < MAX_PROFILES)) {
                        HorizontalProfileGlassDock(
                            profiles = profiles,
                            avatars = avatars,
                            focusedIndex = focusedIndex,
                            canAddProfile = profiles.size < MAX_PROFILES,
                            enabled = interactionEnabled,
                            onProfileTap = onRailItemTap,
                            onAddProfile = onAddProfile,
                            modifier = Modifier.graphicsLayer { alpha = chromeAlpha.value },
                        )
                    }
                } else {
                    // Phone layout: Hero stage on left + Liquid Glass Thumb Wheel rail on right edge
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = if (soloPhone) Alignment.Center else Alignment.CenterStart,
                        ) {
                            if (focusedProfile != null) {
                                PhoneProfileHero(
                                    profile = focusedProfile,
                                    avatars = avatars,
                                    centered = soloPhone,
                                    enabled = interactionEnabled,
                                    onAvatarPositioned = { heroAvatarCenterInWindow = it },
                                    onContinue = { onProfileLaunch(focusedProfile, heroAvatarCenterInWindow) },
                                )
                            } else {
                                EmptyProfilesAddButton(
                                    enabled = interactionEnabled,
                                    onClick = onAddProfile,
                                )
                            }
                        }

                        if (profiles.size > 1) {
                            VerticalThumbWheelRail(
                                profiles = profiles,
                                avatars = avatars,
                                focusedIndex = focusedIndex,
                                canAddProfile = profiles.size < MAX_PROFILES,
                                enabled = interactionEnabled,
                                onScrubIndex = focusProfileAt,
                                onItemTap = onRailItemTap,
                                onAddProfile = onAddProfile,
                                modifier = Modifier.graphicsLayer { alpha = chromeAlpha.value },
                            )
                        }
                    }
                }

                // Quiet footer: solo-profile Add shortcut + optional Sign in with account
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .graphicsLayer { alpha = chromeAlpha.value },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!isTabletLayout && profiles.size == 1 && profiles.size < MAX_PROFILES) {
                        Text(
                            text = "+ ${stringResource(Res.string.compose_profile_add_profile)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(enabled = interactionEnabled, onClick = onAddProfile)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }

                    if (onSignInWithAccount != null) {
                        Text(
                            text = stringResource(Res.string.settings_account_sign_in_with_account),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(enabled = interactionEnabled, onClick = onSignInWithAccount)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        if (onBack != null && interactionEnabled && contentVisible) {
            NuvioBackButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(LocalVerticalBarPadding.current)
                    .padding(start = 16.dp, top = statusBarTop + 8.dp),
            )
        }

        NuvioToastHost(modifier = Modifier.align(Alignment.TopCenter))
        }
    }

    pendingPinSelection?.let { (profile, tapCenter) ->
        PinEntryDialog(
            profileName = profile.name,
            onVerify = { pin -> ProfileRepository.verifyPin(profile.profileIndex, pin) },
            onVerified = {
                pendingPinSelection = null
                if (interactionEnabled && profile.profileIndex != activeProfileIndex) {
                    onProfileSelected(profile, tapCenter)
                }
            },
            onDismiss = { pendingPinSelection = null },
        )
    }
}

@Composable
private fun PhoneProfileHero(
    profile: NuvioProfile,
    avatars: List<AvatarCatalogItem>,
    centered: Boolean,
    enabled: Boolean,
    onAvatarPositioned: (Offset) -> Unit,
    onContinue: () -> Unit,
) {
    val reducedMotion = isReducedMotionEnabled()
    AnimatedContent(
        targetState = profile,
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(tween(120)) togetherWith fadeOut(tween(100))
            } else {
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 16 })
                    .togetherWith(fadeOut(tween(140)))
            }
        },
        label = "phone_profile_hero",
    ) { currentProfile ->
        val displayName = currentProfile.name.ifBlank {
            stringResource(Res.string.profile_label_number, currentProfile.profileIndex)
        }
        Column(
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
            modifier = Modifier.fillMaxWidth(),
        ) {
            ProfileHeroAvatar(
                profile = currentProfile,
                avatars = avatars,
                size = if (centered) 114.dp else 98.dp,
                enabled = enabled,
                onAvatarPositioned = onAvatarPositioned,
                onClick = onContinue,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = displayName,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            )

            if (currentProfile.pinEnabled || currentProfile.profileIndex == 1) {
                Spacer(modifier = Modifier.height(8.dp))
                ProfileStatusChip(profile = currentProfile)
            }

            Spacer(modifier = Modifier.height(24.dp))

            ContinueGlassPill(
                label = stringResource(Res.string.action_continue),
                enabled = enabled,
                onClick = onContinue,
            )
        }
    }
}

@Composable
private fun TabletProfileHero(
    profile: NuvioProfile,
    avatars: List<AvatarCatalogItem>,
    enabled: Boolean,
    onAvatarPositioned: (Offset) -> Unit,
    onContinue: () -> Unit,
) {
    val reducedMotion = isReducedMotionEnabled()
    AnimatedContent(
        targetState = profile,
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(tween(120)) togetherWith fadeOut(tween(100))
            } else {
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 16 })
                    .togetherWith(fadeOut(tween(140)))
            }
        },
        label = "tablet_profile_hero",
    ) { currentProfile ->
        val displayName = currentProfile.name.ifBlank {
            stringResource(Res.string.profile_label_number, currentProfile.profileIndex)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            ProfileHeroAvatar(
                profile = currentProfile,
                avatars = avatars,
                size = 118.dp,
                enabled = enabled,
                onAvatarPositioned = onAvatarPositioned,
                onClick = onContinue,
            )

            Column(
                horizontalAlignment = Alignment.Start,
                modifier = Modifier.widthIn(max = 300.dp),
            ) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (currentProfile.pinEnabled || currentProfile.profileIndex == 1) {
                    Spacer(modifier = Modifier.height(8.dp))
                    ProfileStatusChip(profile = currentProfile)
                }

                Spacer(modifier = Modifier.height(20.dp))

                ContinueGlassPill(
                    label = stringResource(Res.string.action_continue),
                    enabled = enabled,
                    onClick = onContinue,
                )
            }
        }
    }
}

@Composable
private fun ProfileHeroAvatar(
    profile: NuvioProfile,
    avatars: List<AvatarCatalogItem>,
    size: Dp,
    enabled: Boolean,
    onAvatarPositioned: (Offset) -> Unit,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "hero_avatar_press_scale",
    )

    Box(
        modifier = Modifier
            .size(size + 8.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .onGloballyPositioned { coordinates ->
                onAvatarPositioned(
                    coordinates.positionInWindow() + Offset(
                        coordinates.size.width / 2f,
                        coordinates.size.height / 2f,
                    ),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .border(1.5.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClickLabel = stringResource(Res.string.profile_select_accessibility),
                    onClick = onClick,
                )
                .semantics { role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            ProfileAvatarCircle(
                profile = profile,
                avatars = avatars,
                size = size,
                initialFontSize = (size.value * 0.36f).sp,
            )
        }

        if (profile.pinEnabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .ambientLiquidGlass(
                        shape = CircleShape,
                        tint = Color(0xFF0B0D14).copy(alpha = 0.45f),
                        fallback = Color(0xFF0B0D14),
                        blurRadius = 14.dp,
                        refractionHeight = 6.dp,
                        refractionAmount = 10.dp,
                        withVibrancy = true,
                        withHighlight = true,
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = stringResource(Res.string.profile_locked_accessibility),
                    tint = Color.White.copy(alpha = 0.94f),
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun VerticalThumbWheelRail(
    profiles: List<NuvioProfile>,
    avatars: List<AvatarCatalogItem>,
    focusedIndex: Int,
    canAddProfile: Boolean,
    enabled: Boolean,
    onScrubIndex: (Int) -> Unit,
    onItemTap: (Int) -> Unit,
    onAddProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val slotPitchPx = with(density) { (RailSlotSize + RailSlotSpacing).toPx() }
    val topPaddingPx = with(density) { RailPadding.toPx() }

    val railShape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .clip(railShape)
            .ambientLiquidGlass(
                shape = railShape,
                tint = Color(0xFF12141C).copy(alpha = 0.36f),
                fallback = Color(0xFF12141C).copy(alpha = 0.58f),
                blurRadius = 22.dp,
                refractionHeight = 10.dp,
                refractionAmount = 16.dp,
                withVibrancy = true,
                withHighlight = true,
            )
            .border(1.dp, Color.White.copy(alpha = 0.16f), railShape)
            .pointerInput(profiles.size, enabled) {
                if (!enabled || profiles.size <= 1) return@pointerInput
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    val relativeY = (change.position.y - topPaddingPx).coerceAtLeast(0f)
                    val idx = (relativeY / slotPitchPx).toInt().coerceIn(0, profiles.lastIndex)
                    onScrubIndex(idx)
                }
            }
            .padding(RailPadding),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(RailSlotSpacing),
        ) {
            profiles.forEachIndexed { index, profile ->
                val isFocused = index == focusedIndex
                val slotScale by animateFloatAsState(
                    targetValue = if (isFocused) 1f else 0.92f,
                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                    label = "rail_slot_scale",
                )
                val slotAlpha by animateFloatAsState(
                    targetValue = if (isFocused) 1f else 0.72f,
                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                    label = "rail_slot_alpha",
                )
                Box(
                    modifier = Modifier
                        .size(RailSlotSize)
                        .clip(CircleShape)
                        .clickable(
                            enabled = enabled,
                            onClickLabel = stringResource(Res.string.profile_select_accessibility),
                            onClick = { onItemTap(index) },
                        )
                        .graphicsLayer {
                            scaleX = slotScale
                            scaleY = slotScale
                            alpha = slotAlpha
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = isFocused,
                        transitionSpec = {
                            fadeIn(tween(180, easing = FastOutSlowInEasing))
                                .togetherWith(fadeOut(tween(140)))
                        },
                        label = "rail_slot_content",
                    ) { active ->
                        if (active) {
                            RailActiveColorDot(profile = profile)
                        } else {
                            ProfileAvatarCircle(
                                profile = profile,
                                avatars = avatars,
                                size = 38.dp,
                                initialFontSize = 14.sp,
                            )
                        }
                    }
                }
            }

            if (canAddProfile) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .clickable(
                            enabled = enabled,
                            onClickLabel = stringResource(Res.string.compose_profile_add_profile),
                            onClick = onAddProfile,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(Res.string.compose_profile_add_profile),
                        tint = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HorizontalProfileGlassDock(
    profiles: List<NuvioProfile>,
    avatars: List<AvatarCatalogItem>,
    focusedIndex: Int,
    canAddProfile: Boolean,
    enabled: Boolean,
    onProfileTap: (Int) -> Unit,
    onAddProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dockShape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .clip(dockShape)
            .ambientLiquidGlass(
                shape = dockShape,
                tint = Color(0xFF12141C).copy(alpha = 0.36f),
                fallback = Color(0xFF12141C).copy(alpha = 0.58f),
                blurRadius = 22.dp,
                refractionHeight = 10.dp,
                refractionAmount = 16.dp,
                withVibrancy = true,
                withHighlight = true,
            )
            .border(1.dp, Color.White.copy(alpha = 0.16f), dockShape)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        profiles.forEachIndexed { index, profile ->
            val isFocused = index == focusedIndex
            val slotScale by animateFloatAsState(
                targetValue = if (isFocused) 1f else 0.92f,
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                label = "dock_slot_scale",
            )
            val slotAlpha by animateFloatAsState(
                targetValue = if (isFocused) 1f else 0.72f,
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                label = "dock_slot_alpha",
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        scaleX = slotScale
                        scaleY = slotScale
                        alpha = slotAlpha
                    }
                    .clip(CircleShape)
                    .clickable(
                        enabled = enabled,
                        onClickLabel = stringResource(Res.string.profile_select_accessibility),
                        onClick = { onProfileTap(index) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = isFocused,
                    transitionSpec = {
                        fadeIn(tween(180, easing = FastOutSlowInEasing))
                            .togetherWith(fadeOut(tween(140)))
                    },
                    label = "dock_slot_content",
                ) { active ->
                    if (active) {
                        RailActiveColorDot(profile = profile)
                    } else {
                        ProfileAvatarCircle(
                            profile = profile,
                            avatars = avatars,
                            size = 40.dp,
                            initialFontSize = 15.sp,
                        )
                    }
                }
            }
        }

        if (canAddProfile) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                    .clickable(
                        enabled = enabled,
                        onClickLabel = stringResource(Res.string.compose_profile_add_profile),
                        onClick = onAddProfile,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(Res.string.compose_profile_add_profile),
                    tint = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun RailActiveColorDot(
    profile: NuvioProfile,
) {
    val dotColor = remember(profile.avatarColorHex) {
        parseHexColor(profile.avatarColorHex)
    }
    Box(
        modifier = Modifier
            .size(14.dp)
            .clip(CircleShape)
            .background(dotColor)
            .border(2.dp, Color.White, CircleShape),
    )
}

@Composable
private fun ProfileAvatarCircle(
    profile: NuvioProfile,
    avatars: List<AvatarCatalogItem>,
    size: Dp,
    initialFontSize: androidx.compose.ui.unit.TextUnit,
) {
    val avatarColor = remember(profile.avatarColorHex) {
        parseHexColor(profile.avatarColorHex)
    }
    val avatarItem = remember(profile.avatarId, avatars) {
        profile.avatarId?.let { id -> avatars.find { it.id == id } }
    }
    val avatarImageUrl = remember(profile.avatarUrl, avatarItem) {
        profileAvatarImageUrl(profile, avatarItem)
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                if (avatarItem != null) {
                    avatarItem.bgColor?.let { parseHexColor(it) } ?: avatarColor
                } else {
                    avatarColor.copy(alpha = 0.22f)
                },
            )
            .then(
                if (avatarImageUrl == null) {
                    Modifier.border(1.5.dp, avatarColor.copy(alpha = 0.45f), CircleShape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (avatarImageUrl != null) {
            NuvioAsyncImage(
                imageUrl = avatarImageUrl,
                contentDescription = avatarItem?.displayName ?: profile.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                animateIfPossible = true,
            )
        } else if (profile.name.isNotBlank()) {
            Text(
                text = profile.name.take(1).uppercase(),
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = initialFontSize),
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = avatarColor,
                modifier = Modifier.size(size * 0.46f),
            )
        }
    }
}

@Composable
private fun ProfileStatusChip(
    profile: NuvioProfile,
) {
    val label = when {
        profile.profileIndex == 1 && profile.pinEnabled -> "Primary • PIN"
        profile.pinEnabled -> "PIN Protected"
        else -> "Primary"
    }
    val chipShape = RoundedCornerShape(999.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(chipShape)
            .ambientLiquidGlass(
                shape = chipShape,
                tint = Color.White.copy(alpha = 0.08f),
                fallback = Color.White.copy(alpha = 0.1f),
                blurRadius = 14.dp,
                refractionHeight = 6.dp,
                refractionAmount = 10.dp,
                withVibrancy = true,
                withHighlight = true,
            )
            .border(0.75.dp, Color.White.copy(alpha = 0.18f), chipShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        if (profile.pinEnabled) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.82f),
                modifier = Modifier.size(12.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.82f),
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ContinueGlassPill(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "continue_pill_scale",
    )

    val pillShape = RoundedCornerShape(999.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(pillShape)
            .ambientLiquidGlass(
                shape = pillShape,
                tint = Color.White.copy(alpha = 0.12f),
                fallback = Color.White.copy(alpha = 0.14f),
                blurRadius = 18.dp,
                refractionHeight = 8.dp,
                refractionAmount = 14.dp,
                withVibrancy = true,
                withHighlight = true,
            )
            .border(1.dp, Color.White.copy(alpha = 0.24f), pillShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .semantics { role = Role.Button }
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
            color = Color.White,
            fontWeight = FontWeight.Bold,
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun GlassCircleIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .ambientLiquidGlass(
                shape = CircleShape,
                tint = Color.White.copy(alpha = 0.08f),
                fallback = Color.White.copy(alpha = 0.09f),
                blurRadius = 16.dp,
                refractionHeight = 7.dp,
                refractionAmount = 12.dp,
                withVibrancy = true,
                withHighlight = true,
            )
            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .clickable(
                enabled = enabled,
                onClickLabel = contentDescription,
                onClick = onClick,
            )
            .semantics { role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun EmptyProfilesAddButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val buttonShape = RoundedCornerShape(999.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(buttonShape)
            .ambientLiquidGlass(
                shape = buttonShape,
                tint = Color.White.copy(alpha = 0.10f),
                fallback = Color.White.copy(alpha = 0.12f),
                blurRadius = 18.dp,
                refractionHeight = 8.dp,
                refractionAmount = 14.dp,
                withVibrancy = true,
                withHighlight = true,
            )
            .border(1.dp, Color.White.copy(alpha = 0.22f), buttonShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(Res.string.compose_profile_add_profile),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CascadingGreetingHeader(
    greetingText: String,
    subtitleText: String,
    reloginKey: Any,
    ready: Boolean,
    centered: Boolean,
) {
    val reducedMotion = isReducedMotionEnabled()
    val words = remember(greetingText) {
        Regex("\\S+").findAll(greetingText).map { it.value }.toList()
    }
    var revealedWordCount by remember(reloginKey, greetingText) {
        mutableIntStateOf(if (reducedMotion && ready) words.size else 0)
    }
    var subtitleRevealed by remember(reloginKey, greetingText) {
        mutableStateOf(reducedMotion && ready)
    }
    val wordStaggerMs = remember(words.size) {
        if (words.size <= 1) {
            0L
        } else {
            minOf(45L, 200L / (words.size - 1))
        }
    }
    val greetingStyle = MaterialTheme.typography.headlineLarge.copy(
        fontSize = 28.sp,
        letterSpacing = 0.sp,
    )

    // Wait for `ready` so the greeting never starts animating with an initial random index
    // and then restarts when the persisted previous-greeting index resolves from storage.
    LaunchedEffect(reloginKey, greetingText, ready) {
        if (!ready) return@LaunchedEffect
        if (reducedMotion) {
            revealedWordCount = words.size
            subtitleRevealed = true
            return@LaunchedEffect
        }

        revealedWordCount = 0
        subtitleRevealed = false
        coroutineScope {
            words.indices.forEach { wordIndex ->
                launch {
                    delay(wordIndex * wordStaggerMs)
                    revealedWordCount = maxOf(revealedWordCount, wordIndex + 1)
                }
            }
            launch {
                val subtitleDelayMs = minOf(220L, words.size * wordStaggerMs)
                delay(subtitleDelayMs)
                subtitleRevealed = true
            }
        }
    }

    val subtitleAlpha by animateFloatAsState(
        targetValue = if (subtitleRevealed) 0.68f else 0f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "greeting_subtitle_alpha",
    )
    val subtitleTranslationY by animateFloatAsState(
        targetValue = if (subtitleRevealed) 0f else 5f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "greeting_subtitle_translation_y",
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
            verticalArrangement = Arrangement.Center,
        ) {
            words.forEachIndexed { wordIndex, word ->
                Row {
                    CascadingGreetingWord(
                        word = word,
                        revealed = (reducedMotion && ready) || wordIndex < revealedWordCount,
                        style = greetingStyle,
                    )
                    if (wordIndex < words.lastIndex) {
                        // Keep each word's trailing space inside the same FlowRow item so it
                        // cannot orphan on the next visual line.
                        Text(
                            text = " ",
                            style = greetingStyle,
                            color = Color.Transparent,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitleText,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.graphicsLayer {
                alpha = subtitleAlpha
                translationY = subtitleTranslationY * density
            },
        )
    }
}

@Composable
private fun CascadingGreetingWord(
    word: String,
    revealed: Boolean,
    style: androidx.compose.ui.text.TextStyle,
) {
    val alpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "greeting_word_alpha",
    )
    val translationYValue by animateFloatAsState(
        targetValue = if (revealed) 0f else 7f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "greeting_word_translation_y",
    )
    val scale by animateFloatAsState(
        targetValue = if (revealed) 1f else 0.985f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "greeting_word_scale",
    )
    Text(
        text = word,
        style = style,
        color = MaterialTheme.colorScheme.onBackground,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.graphicsLayer {
            this.alpha = alpha
            // The initial 7.dp rise is converted by Compose's layer density at draw time.
            translationY = translationYValue * density
            scaleX = scale
            scaleY = scale
        },
    )
}
