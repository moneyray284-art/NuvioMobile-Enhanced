package com.nuvio.app.features.settings

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.nuvio.app.core.ui.NuvioPosterZoomActionOverlay
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.TrackingListPickerDialog
import com.nuvio.app.core.ui.glass.rememberNuvioBackdrop
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.tracking.TrackingLibraryTab
import com.nuvio.app.features.tracking.TrackingLibraryTabKind
import com.nuvio.app.features.tracking.TrackingProviderId
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w393dp-h852dp-xhdpi")
class ProfileTopThreeTest {
    @get:Rule
    val compose = createComposeRule()

    private val profile = ProfileRepository.activeProfileId
    private val nightFerry = MetaPreview(id = "tt200", type = "movie", name = "Night Ferry", releaseInfo = "2024")

    @BeforeTest
    fun initialize() {
        val context = RuntimeEnvironment.getApplication()
        ThemeSettingsStorage.initialize(context)
        ProfileWatchRecordStorage.initialize(context)
        ProfilePinnedFavoritesStorage.initialize(context)
        clearProfileHighlights()
    }

    @AfterTest
    fun clear() = clearProfileHighlights()

    private fun pin(vararg names: String) = ProfilePinnedFavoritesRepository.saveFavorites(
        profileId = profile,
        items = names.mapIndexed { index, name -> ProfilePinnedFavorite("tt$index", "movie", name) },
    )

    private fun savedNames() =
        decodeProfilePinnedFavorites(ProfilePinnedFavoritesStorage.loadPayload(profile)).map(ProfilePinnedFavorite::name)

    private fun openMenu(preview: MetaPreview) = compose.setContent {
        NuvioTheme {
            var isOpen by remember { mutableStateOf(true) }
            var swapTitle by remember { mutableStateOf<ProfilePinnedFavorite?>(null) }
            Box(Modifier.fillMaxSize()) {
                if (isOpen) {
                    NuvioPosterZoomActionOverlay(
                        imageUrl = null,
                        title = preview.name,
                        subtitle = null,
                        anchor = null,
                        actions = listOfNotNull(profileTopThreeAction(preview, onFull = { swapTitle = it })),
                        backdrop = rememberNuvioBackdrop(),
                        onDismissed = { isOpen = false },
                    )
                }
                swapTitle?.let { title -> ProfileTopThreeSwapSheet(title, onDismiss = { swapTitle = null }) }
            }
        }
    }

    @Test
    fun aPosterIsPinnedFromItsMenu() {
        pin("Low Tide")
        openMenu(nightFerry)
        compose.onNodeWithText("Add to Top 3").performClick()
        compose.waitUntil(5_000) { savedNames() == listOf("Low Tide", "Night Ferry") }
    }

    @Test
    fun aPinnedOneIsTakenOutFromItsMenu() {
        pin("Low Tide", "Night Ferry")
        openMenu(nightFerry.copy(id = "tt1"))
        compose.onNodeWithText("Remove from Top 3").performClick()
        compose.waitUntil(5_000) { savedNames() == listOf("Low Tide") }
    }

    @Test
    fun aFourthTakesThePlaceOfTheOneChosen() {
        pin("Low Tide", "Red Static", "Blue Hour")
        openMenu(nightFerry)
        compose.onNodeWithText("Add to Top 3").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Your Top 3 is full"), 5_000)
        assertEquals(listOf("Low Tide", "Red Static", "Blue Hour"), savedNames())
        compose.onNodeWithText("2").assertExists()
        compose.onNode(hasClickAction() and hasText("Red Static")).performClick()
        compose.waitUntil(5_000) { savedNames() == listOf("Low Tide", "Night Ferry", "Blue Hour") }
        compose.waitUntilDoesNotExist(hasText("Your Top 3 is full"), 5_000)
    }

    /** The box behind the save button of a title page, which the title page puts together the same way. */
    private fun openSaveBox(preview: MetaPreview, trackers: List<TrackingProviderId> = emptyList()) = compose.setContent {
        NuvioTheme {
            var chosen by remember { mutableStateOf(emptyMap<String, Boolean>()) }
            var isOpen by remember { mutableStateOf(true) }
            var swapTitle by remember { mutableStateOf<ProfilePinnedFavorite?>(null) }
            TrackingListPickerDialog(
                visible = isOpen,
                title = preview.name,
                tabs = listOf("Watching", "Plan to Watch", "On Hold", "Completed", "Dropped")
                    .map { list ->
                        TrackingLibraryTab(key = list, title = list, providerId = null, kind = TrackingLibraryTabKind.STATUS)
                    } + trackers.map { tracker ->
                    TrackingLibraryTab(
                        key = "$tracker",
                        title = "Watchlist of ${tracker.displayName}",
                        providerId = tracker,
                        kind = TrackingLibraryTabKind.WATCHLIST,
                    )
                },
                membership = chosen,
                isPending = false,
                errorMessage = null,
                onToggle = { list -> chosen = mapOf(list to true) },
                onSave = { isOpen = false },
                onDismiss = { isOpen = false },
                extraAction = { ProfileTopThreeDialogAction(preview, onFull = { swapTitle = it }) },
            )
            swapTitle?.let { title -> ProfileTopThreeSwapSheet(title, onDismiss = { swapTitle = null }) }
        }
    }

    @Test
    fun theSaveBoxAddsAndRemovesWithoutSaving() {
        pin("Low Tide")
        openSaveBox(nightFerry)
        compose.onNodeWithText("Completed").performClick()
        compose.onNodeWithText("Add to Top 3").performClick()
        compose.waitUntil(5_000) { savedNames() == listOf("Low Tide", "Night Ferry") }
        // The box is still open, with the place it got and the list that was chosen before.
        compose.waitUntilAtLeastOneExists(hasText("Remove from Top 3") and hasText("2"), 5_000)
        compose.onNodeWithText("Completed").assertIsSelected()
        compose.onNodeWithText("Remove from Top 3").performClick()
        compose.waitUntil(5_000) { savedNames() == listOf("Low Tide") }
        compose.onNodeWithText("Add to Top 3").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitUntilDoesNotExist(hasText("Completed"), 5_000)
    }

    @Test
    fun aFullTopThreeAsksOverTheSaveBoxAndGoesBackToIt() {
        pin("Low Tide", "Red Static", "Blue Hour")
        openSaveBox(nightFerry)
        compose.onNodeWithText("On Hold").performClick()
        compose.onNodeWithText("Add to Top 3").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Your Top 3 is full"), 5_000)
        compose.onNode(hasClickAction() and hasText("Low Tide")).performClick()
        compose.waitUntil(5_000) { savedNames() == listOf("Night Ferry", "Red Static", "Blue Hour") }
        compose.waitUntilDoesNotExist(hasText("Your Top 3 is full"), 5_000)
        compose.waitUntilAtLeastOneExists(hasText("Remove from Top 3") and hasText("1"), 5_000)
        compose.onNodeWithText("On Hold").assertIsSelected()
    }

    @Test
    fun theSaveBoxHasItRightBelowTheLibraryWithTrackersToo() {
        openSaveBox(nightFerry, trackers = listOf(TrackingProviderId.TRAKT, TrackingProviderId.SIMKL))
        val row = compose.onNodeWithText("Add to Top 3").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(row.top >= compose.onNodeWithText("Dropped").assertIsDisplayed().getBoundsInRoot().bottom)
        // All of it, and not cut off by the end of the list.
        assertEquals(row, compose.onNodeWithText("Add to Top 3").getBoundsInRoot())
        // It scrolls with the lists, and takes no room from them.
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Watchlist of Simkl"))
        assertTrue(compose.onNodeWithText("Add to Top 3").getUnclippedBoundsInRoot().top < row.top)
    }

    // A phone on its side, where the lists have to make room for what is below them.
    @Test
    @Config(qualifiers = "w740dp-h360dp-land-xhdpi")
    fun theSaveBoxFitsAPhoneOnItsSide() {
        openSaveBox(nightFerry)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Add to Top 3"))
        compose.onNodeWithText("Add to Top 3").assertIsDisplayed()
        compose.onNodeWithText("Save").assertIsDisplayed()
        assertTrue(compose.onNodeWithText("Save").getBoundsInRoot().height >= 44.dp)
    }

    @Test
    fun editingShowsJustTheThreeAndTakesOneOut() {
        pin("Low Tide", "Red Static", "Blue Hour")
        compose.setContent {
            NuvioTheme {
                val pins by ProfilePinnedFavoritesRepository.favoritesByProfile.collectAsState()
                ProfileTopThreeEditSheet(
                    favorites = pins[profile].orEmpty(),
                    onRemove = { pin ->
                        ProfilePinnedFavoritesRepository.saveFavorites(profile, pins[profile].orEmpty() - pin)
                    },
                    onDismiss = {},
                )
            }
        }
        compose.onAllNodesWithText("Remove").assertCountEquals(3)
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onAllNodesWithText("Remove")[1].performClick()
        compose.waitUntil(5_000) { savedNames() == listOf("Low Tide", "Blue Hour") }
        compose.onAllNodesWithText("Remove").assertCountEquals(2)
    }

    @Test
    fun aLiveChannelIsNotOffered() {
        assertNull(nightFerry.copy(type = "channel").toPinnedFavorite())
        assertNull(nightFerry.copy(name = " ").toPinnedFavorite())
        assertEquals("tt200", nightFerry.toPinnedFavorite()?.id)
    }
}
