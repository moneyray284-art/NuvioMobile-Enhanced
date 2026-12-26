package com.nuvio.app.features.player

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Every subtitle that is chosen only after the film is loaded makes the player on iOS load a part of it again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PlayerStartSubtitlesTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val english = AudioTrack(0, "1", "English", "eng")
    private val japanese = AudioTrack(1, "2", "Japanese", "jpn")

    private val englishForced = track(0, "eng", "English (Forced)", isForced = true)
    private val englishFull = track(1, "eng", "English")
    private val englishSdh = track(2, "eng", "English SDH")
    private val french = track(3, "fre", "French")
    private val spanish = track(4, "spa", "Spanish")
    private val filmTracks = listOf(englishForced, englishFull, englishSdh, french, spanish)

    @Before
    fun initialize() {
        val context = RuntimeEnvironment.getApplication()
        listOf("nuvio_player_track_preferences", "nuvio_player_settings").forEach {
            context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()
        }
        PlayerTrackPreferenceStorage.initialize(context)
        PlayerSettingsStorage.initialize(context)
    }

    @After
    fun cleanup() {
        scope.cancel()
    }

    @Test
    fun theLanguageInSettingsIsLoadedAndShown() {
        val runtime = runtime(language = "en")

        val start = runtime.startSubtitles(listOf(japanese), filmTracks)

        assertEquals(englishFull, start?.tracks?.first())
        assertEquals(true, start?.showsFirst)
        assertNothingElseIsChosenLater(runtime, start, listOf(japanese))
    }

    @Test
    fun theOneChosenForThisShowComesBeforeTheLanguageInSettings() {
        val runtime = runtime(language = "en")
        runtime.persistInternalSubtitlePreference(french)

        val start = runtime.startSubtitles(listOf(japanese), filmTracks)

        assertEquals(french, start?.tracks?.first())
        assertEquals(true, start?.showsFirst)
        assertNothingElseIsChosenLater(runtime, start, listOf(japanese))
    }

    @Test
    fun subtitlesThatWereSwitchedOffStayHiddenButAreReady() {
        val runtime = runtime(language = "en")
        runtime.persistInternalSubtitlePreference(null)

        val start = runtime.startSubtitles(listOf(japanese), filmTracks)

        assertEquals(false, start?.showsFirst)
        assertEquals("eng", start?.tracks?.first()?.language)
        assertEquals(2, start?.tracks?.size)
        assertNothingElseIsChosenLater(runtime, start, listOf(japanese))
    }

    @Test
    fun anAddonsSubtitleKeepsTheFilmsOwnInItsLanguageReady() {
        val runtime = runtime(language = "en")
        runtime.persistAddonSubtitlePreference(addonSubtitle("fr"))

        val start = runtime.startSubtitles(listOf(japanese), filmTracks)

        assertEquals(false, start?.showsFirst)
        assertEquals(french, start?.tracks?.first())
    }

    @Test
    fun withoutALanguageInSettingsNothingIsShown() {
        val runtime = runtime(language = SubtitleLanguageOption.NONE)

        val start = runtime.startSubtitles(listOf(japanese), filmTracks)

        assertEquals(false, start?.showsFirst)
        assertEquals(listOf(englishFull, englishSdh), start?.tracks)
        assertNothingElseIsChosenLater(runtime, start, listOf(japanese))
    }

    @Test
    fun aFilmInTheViewersLanguageShowsItsForcedSubtitles() {
        val runtime = runtime(language = "en", useForcedSubtitles = true)

        val start = runtime.startSubtitles(listOf(english), filmTracks)

        assertEquals(englishForced, start?.tracks?.first())
        assertEquals(true, start?.showsFirst)
        assertNothingElseIsChosenLater(runtime, start, listOf(english))
    }

    @Test
    fun theAudioThatWillPlayDecidesAboutForcedSubtitles() {
        val runtime = runtime(language = "en", useForcedSubtitles = true, audioLanguage = "ja")

        val start = runtime.startSubtitles(listOf(english, japanese), filmTracks)

        assertEquals(englishFull, start?.tracks?.first())
        assertEquals(true, start?.showsFirst)
    }

    @Test
    fun aSecondChoiceWaitsForTheAddonsButIsReady() {
        val runtime = runtime(language = "de", secondLanguage = "fr")

        val start = runtime.startSubtitles(listOf(japanese), filmTracks)

        assertEquals(false, start?.showsFirst)
        assertEquals(french, start?.tracks?.first())
    }

    @Test
    fun anotherQualityStartsWithTheSubtitleOfTheOneBefore() {
        val runtime = runtime(language = "en")
        runtime.persistInternalSubtitlePreference(french)
        runtime.subtitleTracks = filmTracks
        runtime.selectedSubtitleIndex = spanish.index
        runtime.rememberCurrentTrackPreferenceForEngineSwitch(null)

        // The same subtitles in another order.
        val otherTracks = listOf(track(0, "spa", "Spanish"), track(1, "fre", "French"), track(2, "eng", "English"))
        val start = runtime.startSubtitles(listOf(japanese), otherTracks)

        assertEquals(otherTracks[0], start?.tracks?.first())
        assertEquals(true, start?.showsFirst)
    }

    @Test
    fun aFilmWithoutSubtitlesOfItsOwnLeavesNothingToChoose() {
        assertNull(runtime(language = "en").startSubtitles(listOf(japanese), emptyList()))
    }

    @Test
    fun aSingleSubtitleIsLoadedOnce() {
        val start = runtime(language = "en").startSubtitles(listOf(japanese), listOf(englishFull))

        assertEquals(StartSubtitles(listOf(englishFull), showsFirst = true), start)
    }

    private fun assertNothingElseIsChosenLater(
        runtime: PlayerScreenRuntime,
        start: StartSubtitles?,
        audio: List<AudioTrack>,
    ) {
        val shown = start?.tracks?.first()?.takeIf { start.showsFirst }
        val controller = LoadedController(
            audio = audio.mapIndexed { index, track -> track.copy(isSelected = index == 0) },
            subtitles = filmTracks.map { it.copy(isSelected = it == shown) },
        )
        runtime.playerController = controller
        runtime.playerControllerSourceUrl = runtime.activeSourceUrl
        runtime.playbackSnapshot = PlayerPlaybackSnapshot(isLoading = false)

        repeat(3) { runtime.refreshTracks() }

        assertEquals(emptyList(), controller.selections.filter { it != (shown?.index ?: -1) })
        assertEquals(shown?.index ?: -1, runtime.selectedSubtitleIndex)
    }

    private fun runtime(
        language: String,
        secondLanguage: String? = null,
        useForcedSubtitles: Boolean = false,
        audioLanguage: String? = null,
    ) = testPlayerRuntime(contentType = "movie", sourceUrl = "https://example.com/film.mkv").apply {
        scope = this@PlayerStartSubtitlesTest.scope
        playerSettingsUiState = PlayerSettingsUiState(
            preferredSubtitleLanguage = language,
            secondaryPreferredSubtitleLanguage = secondLanguage,
            subtitleStyle = SubtitleStyleState(useForcedSubtitles = useForcedSubtitles),
        ).let { if (audioLanguage != null) it.copy(preferredAudioLanguage = audioLanguage) else it }
        resetIdentityStateIfNeeded()
    }

    private fun track(index: Int, language: String, label: String, isForced: Boolean = false) =
        SubtitleTrack(index = index, id = "${index + 1}", label = label, language = language, isForced = isForced)

    private fun addonSubtitle(language: String) = AddonSubtitle(
        id = "addon",
        url = "https://example.com/addon.srt",
        language = language,
        display = language,
        addonName = "Test",
    )

    private class LoadedController(
        private val audio: List<AudioTrack>,
        private val subtitles: List<SubtitleTrack>,
    ) : PlayerEngineController {
        val selections = mutableListOf<Int>()

        override fun getAudioTracks() = audio
        override fun getSubtitleTracks() = subtitles
        override fun selectSubtitleTrack(index: Int) {
            selections += index
        }

        override fun play() = Unit
        override fun pause() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun seekBy(offsetMs: Long) = Unit
        override fun retry() = Unit
        override fun setPlaybackSpeed(speed: Float) = Unit
        override fun applyAudioLanguagePreferences(languages: List<String>) = Unit
        override fun selectAudioTrack(index: Int) = Unit
        override fun setSubtitleUri(url: String) = Unit
        override fun clearExternalSubtitle() = Unit
        override fun clearExternalSubtitleAndSelect(trackIndex: Int) = Unit
    }
}
