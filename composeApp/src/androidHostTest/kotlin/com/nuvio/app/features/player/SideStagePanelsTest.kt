package com.nuvio.app.features.player

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.details.MetaPerson
import com.nuvio.app.features.party.ActiveParty
import com.nuvio.app.features.party.PartyMedia
import com.nuvio.app.features.party.PartyMember
import com.nuvio.app.features.party.PartyMemberStatus
import com.nuvio.app.features.party.PartyPanel
import com.nuvio.app.features.party.PartyPresence
import com.nuvio.app.features.party.PartyUiState
import com.nuvio.app.features.player.skip.SubmitIntroSidePanel
import com.nuvio.app.features.ratings.UserRatingSidePanel
import com.nuvio.app.features.tracking.TrackingExternalIds
import com.nuvio.app.features.tracking.TrackingMediaKind
import com.nuvio.app.features.tracking.TrackingRatingScope
import com.nuvio.app.features.tracking.TrackingRatingTarget
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w844dp-h390dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SideStagePanelsTest {
    @get:Rule val compose = createComposeRule()

    private val stage = checkNotNull(sideStageLayout(844.dp, 390.dp, 59.dp, 59.dp, 0.dp, 21.dp, 16f / 9f))
    private val picked = mutableListOf<Any?>()
    private var dismissed = 0

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(844.dp, 390.dp)) {
                    CompositionLocalProvider(LocalPlayerSideStage provides stage, content = content)
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    /** Only once: the panel over the film must not open as well. */
    private fun assertInPanel(text: String) {
        compose.onAllNodesWithText(text).assertCountEquals(1)
        val bounds = compose.onNodeWithText(text).getUnclippedBoundsInRoot()
        val panel = stage.panel
        assertTrue(
            bounds.left >= panel.x - 1.dp && bounds.right <= panel.x + panel.width + 1.dp &&
                bounds.top >= panel.y - 1.dp && bounds.bottom <= panel.y + panel.height + 1.dp,
            "$text at $bounds, panel $panel",
        )
    }

    private fun isChosen(text: String): Boolean =
        compose.onNode(hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
            .fetchSemanticsNode().config[SemanticsProperties.Selected]

    @Test
    fun audioTracksAreBesideTheFilm() {
        show {
            AudioTrackModal(
                visible = true,
                audioTracks = listOf(
                    AudioTrack(0, "a", "English 5.1", "en"),
                    AudioTrack(1, "b", "Director's commentary", "en"),
                ),
                selectedIndex = 0,
                onTrackSelected = { picked += it },
                onDismiss = { dismissed++ },
            )
        }
        assertInPanel("English 5.1")
        assertInPanel("Director's commentary")
        assertTrue(isChosen("English 5.1"))
        compose.onNodeWithText("Director's commentary").performClick()
        assertEquals(listOf<Any?>(1), picked)
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun oneTapGoesToAChapter() {
        show {
            PlayerChaptersPanel(
                visible = true,
                chapters = listOf(
                    PlayerChapter(startMs = 0L, title = "Tide out"),
                    PlayerChapter(startMs = 60_000L, title = null),
                    PlayerChapter(startMs = 120_000L, title = "Morning"),
                ),
                positionMs = 70_000L,
                durationMs = 200_000L,
                onChapterSelected = { picked += it },
                onDismiss = { dismissed++ },
                cinemaDenseSurface = true,
            )
        }
        listOf("Tide out", "Chapter 2", "Morning", "02:00").forEach(::assertInPanel)
        assertTrue(isChosen("Chapter 2"))
        compose.onNodeWithText("Morning").performClick()
        assertEquals(listOf<Any?>(2), picked)
    }

    private val episode = PlayerCastRequest("tt1", "series", null, season = 1, episode = 3)
    private val showCast = listOf(MetaPerson("Paul Whitcomb", "The Keeper"))

    private fun showCastPanel(request: PlayerCastRequest, found: List<MetaPerson>) = show {
        PlayerCastPanel(
            visible = true,
            request = request,
            titleCast = showCast,
            onDismiss = { dismissed++ },
            cinemaDenseSurface = true,
            loadCast = { picked += it; found },
        )
    }

    @Test
    fun theCastOfTheEpisodeIsBesideTheFilmAndOnlyToRead() {
        showCastPanel(
            episode,
            listOf(MetaPerson("Mara Linden", "Ingrid Vale", tmdbId = 7), MetaPerson("Tobias Renn", "Captain Holm", tmdbId = 8)),
        )
        listOf("In this episode", "Mara Linden", "Ingrid Vale", "Tobias Renn", "Captain Holm").forEach(::assertInPanel)
        compose.onNodeWithText("Paul Whitcomb").assertDoesNotExist()
        compose.onNodeWithText("Tobias Renn").assertHasNoClickAction()
        assertEquals(listOf<Any?>(episode), picked)
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun theCastOfTheShowIsNotSaidToBeInTheEpisode() {
        showCastPanel(episode, emptyList())
        listOf("Cast", "Paul Whitcomb").forEach(::assertInPanel)
        compose.onNodeWithText("In this episode").assertDoesNotExist()
    }

    @Test
    fun theCastListStaysWhileItIsLookedUpAgain() {
        val open = mutableStateOf(true)
        val asked = mutableListOf<CompletableDeferred<List<MetaPerson>>>()
        show {
            PlayerCastPanel(
                visible = open.value,
                request = episode,
                titleCast = showCast,
                onDismiss = {},
                cinemaDenseSurface = true,
                loadCast = { CompletableDeferred<List<MetaPerson>>().also { asked += it }.await() },
            )
        }
        asked.single().complete(emptyList())
        compose.waitForIdle()
        assertInPanel("Paul Whitcomb")

        open.value = false
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        open.value = true
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals(2, asked.size)
        assertInPanel("Paul Whitcomb")

        asked.last().complete(listOf(MetaPerson("Mara Linden", "Ingrid Vale")))
        compose.waitForIdle()
        listOf("In this episode", "Mara Linden").forEach(::assertInPanel)
    }

    @Test
    fun aFaceThatDoesNotLoadHasTheFirstLettersOfTheName() {
        val photo = File.createTempFile("face", ".png")
        val plain = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.GRAY) }
        photo.outputStream().use { plain.compress(Bitmap.CompressFormat.PNG, 100, it) }
        try {
            showCastPanel(
                episode,
                listOf(
                    MetaPerson("Mara Linden", "Ingrid Vale", photo = "nothing://loads/this"),
                    MetaPerson("Tobias Renn", "Captain Holm", photo = "file://${photo.path}"),
                ),
            )
            compose.waitUntil(5_000) { hasLettersBeside("Mara Linden") }
            assertFalse(hasLettersBeside("Tobias Renn"))
        } finally {
            photo.delete()
        }
    }

    /** Whether anything stands out in the middle of the face, which only the letters do. */
    private fun hasLettersBeside(name: String): Boolean {
        // The row is one block to read out, so this is where the row starts, and with it the face.
        val row = compose.onNodeWithText(name).getUnclippedBoundsInRoot()
        val screen = compose.onRoot().captureToImage().toPixelMap()
        val x = row.left.value.toInt() + 24
        val y = ((row.top + row.bottom).value / 2).toInt()
        val shades = (x - 14..x + 14).flatMap { px -> (y - 8..y + 8).map { py -> screen[px, py].green } }
        return shades.max() - shades.min() > 0.2f
    }

    @Test
    fun theCastOfAFilmStopsAtTheLimit() {
        val people = List(CastListLimit + 5) { MetaPerson("Person ${it + 1}", tmdbId = it + 1) }
        showCastPanel(episode.copy(type = "movie", season = null, episode = null), people)
        assertInPanel("In this movie")
        compose.onNode(hasScrollToNodeAction()).performScrollToIndex(CastListLimit - 1)
        assertInPanel("Person $CastListLimit")
        compose.onNodeWithText("Person ${CastListLimit + 1}").assertDoesNotExist()
    }

    @Test
    fun qualitiesAreBesideTheFilm() {
        fun variant(height: Int) = PlayerQualityVariant(
            id = "v$height", name = "${height}p", width = height * 16 / 9, height = height, bandwidth = height * 4_000L,
            codecs = "avc1", audioGroupId = null, absoluteUri = "u$height", playbackUrl = "u$height",
        )
        show {
            PlayerQualityPanel(
                visible = true,
                state = PlayerQualitySelectionState(variants = listOf(variant(1080), variant(720)), recommendedVariantId = "v1080"),
                selectedQualityId = "v720",
                onQualitySelected = { picked += it },
                onDismiss = { dismissed++ },
                cinemaDenseSurface = true,
            )
        }
        listOf("Quality", "1080p", "720p", "Recommended compatible quality").forEach(::assertInPanel)
        assertTrue(isChosen("720p"))
        compose.onNodeWithText("1080p").performClick()
        compose.onNodeWithText("Recommended compatible quality").performClick()
        assertEquals(listOf<Any?>("v1080", null), picked)
    }

    @Test
    fun videoSettingsAreBesideTheFilm() {
        show {
            IosVideoSettingsModal(
                visible = true,
                settings = PlayerSettingsUiState(),
                onSettingsChanged = {},
                onDismiss = { dismissed++ },
                cinemaDenseSurface = true,
            )
        }
        assertInPanel("Video")
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun playbackInfoIsBesideTheFilm() {
        show {
            PlaybackInfoModal(
                visible = true,
                mediaInfoJson = """{"videoCodec":"hevc","videoWidth":3840,"videoHeight":2160,"hdrFormat":"hdr"}""",
                onDismiss = { dismissed++ },
                cinemaDenseSurface = true,
            )
        }
        listOf("Playback Info", "Video Stream", "hevc", "3840x2160").forEach(::assertInPanel)
    }

    @Test
    fun discTitlesAreBesideTheFilm() {
        show {
            PlayerDiscTitlesPanel(
                visible = true,
                titles = testDiscTitles(),
                activeIndex = 0,
                onTitleSelected = { picked += it },
                onDismiss = { dismissed++ },
            )
        }
        listOf("00800", "00012").forEach(::assertInPanel)
        compose.onNodeWithText("00012").performClick()
        assertEquals(listOf<Any?>(1), picked)
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun submitIntroIsBesideTheFilm() {
        show { SubmitIntroOnStage(onStart = { picked += it }, onDismiss = { dismissed++ }) }
        listOf("Intro", "Recap", "Outro").forEach(::assertInPanel)
        compose.onAllNodesWithText("Capture")[0].performClick()
        assertEquals(listOf<Any?>("02:05"), picked)
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun ratingIsBesideTheFilm() {
        // The ring that shows a rating being loaded keeps turning here.
        compose.mainClock.autoAdvance = false
        show { RatingOnStage(onDismiss = { dismissed++ }) }
        listOf("The Low Water", "Saltmarsh · S1E4").forEach(::assertInPanel)
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun theMoreMenuTakesThePlaceOfTheOpenPanel() {
        val menus = StageMenuSlot()
        show {
            CompositionLocalProvider(LocalStageMenuSlot provides menus) {
                StageMenuPanel(menus)
                PlayerControlActions(
                    playbackSnapshot = PlayerPlaybackSnapshot(), displayedPositionMs = 0L, showRemainingTime = false,
                    onRuntimeClick = {}, metrics = PlayerLayoutMetrics.fromWidth(844.dp), resizeMode = PlayerResizeMode.Fit,
                    onSubtitleClick = {}, onAudioClick = {}, onSourcesClick = {}, onEpisodesClick = {}, onNextEpisodeClick = null,
                    onSpeedClick = {}, onResizeModeClick = {}, onVideoSettingsClick = null, onOpenInExternalPlayer = null,
                    onStreamInfoClick = {}, onSubmitIntroClick = null, onInteraction = {}, cinemaLayout = true,
                    onDiscTitlesClick = { picked += "disc" }, dockFit = CinemaDockFit(stage.info.width, null),
                )
            }
        }
        compose.onNodeWithContentDescription("More controls").performClick()
        compose.waitForIdle()
        assertInPanel("More controls")
        assertInPanel("Disc titles")
        compose.onNodeWithText("Disc titles").performClick()
        compose.waitForIdle()
        assertEquals(listOf<Any?>("disc"), picked)
        compose.onAllNodesWithText("Disc titles").assertCountEquals(0)
    }

    @Test
    fun thePartyIsBesideTheFilm() {
        var chat = false
        show { PartyOnStage(party = testParty(), showChat = false, onShowChat = { chat = it }, onDismiss = { dismissed++ }) }
        listOf("Watch party", "Maya (You)", "Party", "Chat").forEach(::assertInPanel)
        compose.onNodeWithText("Chat").performClick()
        assertTrue(chat)
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(1, dismissed)
    }
}

internal fun testDiscTitles() = listOf(
    PlayerDiscTitle(name = "00800.mpls", durationMs = 7_200_000L, clipCount = 1, isFeature = true),
    PlayerDiscTitle(name = "00012.mpls", durationMs = 600_000L, clipCount = 2, isFeature = false),
)

@Composable
internal fun SubmitIntroOnStage(onStart: (String) -> Unit = {}, onDismiss: () -> Unit = {}) {
    SubmitIntroSidePanel(
        visible = true, imdbId = "tt1", season = 1, episode = 4, currentTimeSec = 125.0,
        segmentType = "intro", onSegmentTypeChange = {},
        startTimeStr = "00:00", onStartTimeChange = onStart, endTimeStr = "00:00", onEndTimeChange = {},
        onDismiss = onDismiss, onSuccess = {},
    )
}

@Composable
internal fun RatingOnStage(onDismiss: () -> Unit = {}) {
    UserRatingSidePanel(
        visible = true,
        target = TrackingRatingTarget(
            scope = TrackingRatingScope.EPISODE,
            kind = TrackingMediaKind.SHOW,
            ids = TrackingExternalIds(imdb = "tt1"),
            season = 1,
            episode = 4,
        ),
        title = "The Low Water",
        subtitle = "Saltmarsh · S1E4",
        onDismiss = onDismiss,
    )
}

internal fun testParty(): ActiveParty {
    val media = PartyMedia(type = "movie", metaId = "tt1", metaType = "movie", title = "Saltmarsh")
    return ActiveParty(
        id = "p",
        code = "K7QX",
        memberId = "1",
        hostMemberId = "1",
        members = listOf(
            PartyMember("1", "Maya", avatarColor = "#5B8DEF"),
            PartyMember("2", "Leo", avatarColor = "#D9755B"),
        ),
        presence = listOf("1", "2").associateWith { PartyPresence(it, PartyMemberStatus.Ready, media.key) },
        media = media,
        maxMembers = 3,
        connected = true,
    )
}

@Composable
internal fun PartyOnStage(party: ActiveParty?, showChat: Boolean, onShowChat: (Boolean) -> Unit = {}, onDismiss: () -> Unit = {}) {
    PartyPanel(
        visible = true,
        width = 380.dp,
        modal = true,
        cinema = true,
        state = PartyUiState(party = party),
        showChat = showChat,
        onShowChatChange = onShowChat,
        playerMedia = testParty().media,
        isSupported = true,
        canStart = true,
        onStart = {},
        onSwitchParty = {},
        onWatchWithParty = {},
        onLeave = {},
        onEnd = {},
        onRemove = {},
        onHostOnlyChange = {},
        canShareStream = true,
        onSharingChange = {},
        behindMs = null,
        onCatchUp = {},
        onDismiss = onDismiss,
    )
}
