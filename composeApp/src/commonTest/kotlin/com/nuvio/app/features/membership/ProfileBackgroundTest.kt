package com.nuvio.app.features.membership

import com.nuvio.app.features.profiles.NuvioProfile
import com.nuvio.app.features.profiles.ProfileBackgroundPreloadTarget
import com.nuvio.app.features.profiles.catalogProfileBackgroundMemoryCacheKey
import com.nuvio.app.features.profiles.customProfileBackgroundMemoryCacheKey
import com.nuvio.app.features.profiles.prioritizedProfileBackgroundPreloadTargets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileBackgroundTest {
    @Test
    fun backgroundDoesNotRenderWithoutEntitlement() {
        val profile = NuvioProfile(profileBackgroundId = "aurora")

        assertNull(resolveProfileBackground(profile, CosmeticEntitlements.None))
    }

    @Test
    fun customBackgroundTakesPriorityWhenEntitled() {
        val profile = NuvioProfile(
            profileBackgroundId = "aurora",
            profileBackgroundUrl = "https://example.com/background.png",
        )
        val entitlements = CosmeticEntitlements(setOf(CosmeticEntitlement.PROFILE_BACKGROUNDS))

        assertEquals(
            ProfileBackgroundSelection.Custom("https://example.com/background.png"),
            resolveProfileBackground(profile, entitlements),
        )
    }

    @Test
    fun customBackgroundCacheKeyIsDeterministicAndUniquePerUrl() {
        val firstUrl = "https://i.ibb.co/abc123/spiderman.jpg"
        val secondUrl = "https://i.ibb.co/xyz789/spiderman.jpg"

        val firstKey = customProfileBackgroundCacheKey(firstUrl)
        val trimmedKey = customProfileBackgroundCacheKey("  $firstUrl  ")
        val secondKey = customProfileBackgroundCacheKey(secondUrl)

        assertEquals(firstKey, trimmedKey)
        assertNotEquals(firstKey, secondKey)
        assertTrue(firstKey.endsWith(".jpg"))
        assertEquals(
            customProfileBackgroundMemoryCacheKey(firstUrl),
            customProfileBackgroundMemoryCacheKey(firstUrl),
        )
        assertNotEquals(
            customProfileBackgroundMemoryCacheKey(firstUrl),
            customProfileBackgroundMemoryCacheKey(secondUrl),
        )
    }

    @Test
    fun customBackgroundCacheKeyFallsBackToImgExtensionForQueryOrNoExtension() {
        val noExt = customProfileBackgroundCacheKey("https://i.ibb.co/abc123/image?foo=bar.png")
        val withQuery = customProfileBackgroundCacheKey("https://i.ibb.co/abc123/photo.WEBP?size=full")

        assertTrue(noExt.endsWith(".img"))
        assertTrue(withQuery.endsWith(".webp"))
    }

    @Test
    fun looksLikeHtmlPayloadRejectsHtmlAndAllowsImageBytes() {
        assertTrue(looksLikeHtmlPayload("  \n<!DOCTYPE html><html></html>".encodeToByteArray()))
        assertTrue(looksLikeHtmlPayload("<html><body>404</body></html>".encodeToByteArray()))
        assertFalse(looksLikeHtmlPayload(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)))
        assertFalse(looksLikeHtmlPayload("<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".encodeToByteArray()))
    }

    @Test
    fun prioritizedPreloadTargetsFocusActiveProfileAndKeepProfilesSeparate() {
        val profiles = listOf(
            NuvioProfile(profileIndex = 1, name = "Guest"),
            NuvioProfile(profileIndex = 2, name = "Ray", profileBackgroundUrl = "https://i.ibb.co/aaa/spider.jpg"),
            NuvioProfile(profileIndex = 3, name = "Kids", profileBackgroundId = "aurora"),
        )

        val targets = prioritizedProfileBackgroundPreloadTargets(profiles, activeProfileIndex = 2)

        assertEquals(
            listOf(
                ProfileBackgroundPreloadTarget(backgroundId = null, backgroundUrl = "https://i.ibb.co/aaa/spider.jpg"),
                ProfileBackgroundPreloadTarget(backgroundId = "aurora", backgroundUrl = null),
            ),
            targets,
        )
        assertNotEquals(
            catalogProfileBackgroundMemoryCacheKey("aurora", assetVersion = 1, isPortrait = true),
            catalogProfileBackgroundMemoryCacheKey("aurora", assetVersion = 1, isPortrait = false),
        )
    }
}
