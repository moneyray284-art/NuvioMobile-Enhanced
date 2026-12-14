package com.nuvio.app.features.profiles

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.Size
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.ProfileMeshBackground
import com.nuvio.app.features.membership.CosmeticEntitlements
import com.nuvio.app.features.membership.MemberAccessRepository
import com.nuvio.app.features.membership.ProfileBackgroundRepository
import com.nuvio.app.features.membership.ProfileBackgroundSelection
import com.nuvio.app.features.membership.customProfileBackgroundCacheKey
import com.nuvio.app.features.membership.resolveProfileBackground

internal data class ProfileBackgroundPreloadTarget(
    val backgroundId: String?,
    val backgroundUrl: String?,
)

private class ProfileBackgroundRenderTarget(
    val key: String,
    val data: Any,
    val memoryCacheKey: String,
    val fallbackUrl: String? = null,
) {
    override fun equals(other: Any?): Boolean =
        other is ProfileBackgroundRenderTarget && key == other.key

    override fun hashCode(): Int = key.hashCode()
}

internal fun prioritizedProfileBackgroundPreloadTargets(
    profiles: List<NuvioProfile>,
    activeProfileIndex: Int?,
): List<ProfileBackgroundPreloadTarget> {
    if (profiles.isEmpty()) return emptyList()
    val focusedIdx = activeProfileIndex
        ?.let { preferred -> profiles.indexOfFirst { it.profileIndex == preferred } }
        ?.takeIf { it >= 0 }
        ?: 0
    val ordered = buildList(profiles.size) {
        add(profiles[focusedIdx])
        profiles.forEachIndexed { index, profile ->
            if (index != focusedIdx) add(profile)
        }
    }
    return ordered
        .mapNotNull { profile ->
            val id = profile.profileBackgroundId?.trim()?.takeIf { it.isNotBlank() }
            val url = profile.profileBackgroundUrl?.trim()?.takeIf { it.isNotBlank() }
            if (id == null && url == null) null else ProfileBackgroundPreloadTarget(id, url)
        }
        .distinct()
}

internal fun customProfileBackgroundMemoryCacheKey(url: String): String =
    "profile-bg-custom-${customProfileBackgroundCacheKey(url)}"

internal fun catalogProfileBackgroundMemoryCacheKey(
    id: String,
    assetVersion: Int,
    isPortrait: Boolean,
): String = "profile-bg-catalog-$id-v$assetVersion-${if (isPortrait) "portrait" else "landscape"}"

internal fun buildProfileBackgroundImageRequest(
    context: PlatformContext,
    data: Any,
    memoryCacheKey: String,
    widthPx: Int,
    heightPx: Int,
): ImageRequest = ImageRequest.Builder(context)
    .data(data)
    .memoryCacheKey(memoryCacheKey)
    .apply {
        if (widthPx > 0 && heightPx > 0) {
            size(Size(widthPx, heightPx))
        }
    }
    .scale(Scale.FILL)
    .precision(Precision.INEXACT)
    .crossfade(false)
    .build()

internal suspend fun preloadProfileBackgrounds(
    context: PlatformContext,
    targets: List<ProfileBackgroundPreloadTarget>,
    entitlements: CosmeticEntitlements,
    widthPx: Int,
    heightPx: Int,
    isPortrait: Boolean,
) {
    if (targets.isEmpty() || widthPx <= 0 || heightPx <= 0) return
    val imageLoader = SingletonImageLoader.get(context)
    for (target in targets) {
        val selection = resolveProfileBackground(
            profile = NuvioProfile(
                profileBackgroundId = target.backgroundId,
                profileBackgroundUrl = target.backgroundUrl,
            ),
            entitlements = entitlements,
        ) ?: continue
        when (selection) {
            is ProfileBackgroundSelection.Custom -> {
                val data: Any = ProfileBackgroundRepository.ensureCustomBackgroundCached(selection.url)
                    ?: selection.url
                imageLoader.execute(
                    buildProfileBackgroundImageRequest(
                        context = context,
                        data = data,
                        memoryCacheKey = customProfileBackgroundMemoryCacheKey(selection.url),
                        widthPx = widthPx,
                        heightPx = heightPx,
                    ),
                )
            }
            is ProfileBackgroundSelection.Catalog -> {
                val item = ProfileBackgroundRepository.preloadCatalogBackground(
                    id = selection.id,
                    portrait = isPortrait,
                ) ?: continue
                val usesPortrait = isPortrait && item.portraitImageBytes != null
                val bytes = if (usesPortrait) item.portraitImageBytes else item.landscapeImageBytes
                if (bytes != null) {
                    imageLoader.execute(
                        buildProfileBackgroundImageRequest(
                            context = context,
                            data = bytes,
                            memoryCacheKey = catalogProfileBackgroundMemoryCacheKey(
                                id = item.id,
                                assetVersion = item.assetVersion,
                                isPortrait = usesPortrait,
                            ),
                            widthPx = widthPx,
                            heightPx = heightPx,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
fun ProfileBackgroundBackdrop(
    profile: NuvioProfile?,
    modifier: Modifier = Modifier,
) {
    val memberAccess by remember {
        MemberAccessRepository.ensureStarted()
        MemberAccessRepository.access
    }.collectAsStateWithLifecycle()
    val backgroundCatalog by ProfileBackgroundRepository.catalog.collectAsStateWithLifecycle()
    val customBackgroundFiles by ProfileBackgroundRepository.customBackgroundFiles.collectAsStateWithLifecycle()
    val platformContext = LocalPlatformContext.current
    val profileColor = remember(profile?.avatarColorHex) {
        profile?.avatarColorHex?.let(::parseHexColor) ?: Color(0xFF1E88E5)
    }
    val backgroundSelection = remember(
        profile?.profileBackgroundId,
        profile?.profileBackgroundUrl,
        memberAccess.entitlements,
    ) {
        profile?.let { resolveProfileBackground(it, memberAccess.entitlements) }
    }
    val customUrl = (backgroundSelection as? ProfileBackgroundSelection.Custom)?.url
    val peekedCustomFileUrl = remember(customUrl) {
        customUrl?.let(ProfileBackgroundRepository::peekCachedCustomBackgroundUrl)
    }
    val cachedCustomFileUrl = customUrl?.let { customBackgroundFiles[it] } ?: peekedCustomFileUrl

    BoxWithConstraints(modifier = modifier) {
        val viewportWidthPx = constraints.maxWidth
        val viewportHeightPx = constraints.maxHeight
        val isPortrait = maxHeight > maxWidth
        var failedCustomUrl by remember(backgroundSelection) { mutableStateOf<String?>(null) }

        LaunchedEffect(backgroundSelection, isPortrait) {
            when (val selection = backgroundSelection) {
                is ProfileBackgroundSelection.Catalog -> {
                    ProfileBackgroundRepository.loadSelectedAndPreload(selection.id, isPortrait)
                }
                is ProfileBackgroundSelection.Custom -> {
                    if (ProfileBackgroundRepository.peekCachedCustomBackgroundUrl(selection.url) == null) {
                        val cached = ProfileBackgroundRepository.ensureCustomBackgroundCached(selection.url)
                        if (cached == null) {
                            failedCustomUrl = selection.url
                        }
                    }
                }
                null -> Unit
            }
        }

        val renderTarget: ProfileBackgroundRenderTarget? = when (val selection = backgroundSelection) {
            is ProfileBackgroundSelection.Catalog -> backgroundCatalog
                .firstOrNull { it.id == selection.id }
                ?.let { background ->
                    val usesPortrait = isPortrait && background.portraitImageBytes != null
                    val bytes = if (usesPortrait) {
                        background.portraitImageBytes
                    } else {
                        background.landscapeImageBytes
                    }
                    bytes?.let { imageBytes ->
                        val memoryKey = catalogProfileBackgroundMemoryCacheKey(
                            id = background.id,
                            assetVersion = background.assetVersion,
                            isPortrait = usesPortrait,
                        )
                        ProfileBackgroundRenderTarget(
                            key = memoryKey,
                            data = imageBytes,
                            memoryCacheKey = memoryKey,
                        )
                    }
                }
            is ProfileBackgroundSelection.Custom -> {
                val resolvedData = cachedCustomFileUrl ?: selection.url.takeIf { failedCustomUrl == it }
                resolvedData?.let { data ->
                    val memoryKey = customProfileBackgroundMemoryCacheKey(selection.url)
                    ProfileBackgroundRenderTarget(
                        key = memoryKey,
                        data = data,
                        memoryCacheKey = memoryKey,
                        fallbackUrl = selection.url.takeIf { data != it },
                    )
                }
            }
            null -> null
        }

        ProfileMeshBackground(
            profileColor = profileColor,
            modifier = Modifier.fillMaxSize(),
        )
        Crossfade(
            targetState = renderTarget,
            animationSpec = tween(NuvioTokens.Motion.slowMillis),
            modifier = Modifier.fillMaxSize(),
            label = "profile_background",
        ) { target ->
            if (target != null) {
                var useFallbackUrl by remember(target.key, target.data) { mutableStateOf(false) }
                val activeData = if (useFallbackUrl && target.fallbackUrl != null) {
                    target.fallbackUrl
                } else {
                    target.data
                }
                val request = remember(
                    platformContext,
                    target.key,
                    activeData,
                    viewportWidthPx,
                    viewportHeightPx,
                ) {
                    buildProfileBackgroundImageRequest(
                        context = platformContext,
                        data = activeData,
                        memoryCacheKey = target.memoryCacheKey,
                        widthPx = viewportWidthPx,
                        heightPx = viewportHeightPx,
                    )
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onError = {
                        if (!useFallbackUrl && target.fallbackUrl != null) {
                            ProfileBackgroundRepository.evictCustomBackgroundCache(target.fallbackUrl)
                            useFallbackUrl = true
                        }
                    },
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f)),
                )
            }
        }
    }
}
