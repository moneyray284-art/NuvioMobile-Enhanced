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
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.nuvio.app.core.ui.NuvioPosterZoomActionOverlay
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.glass.rememberNuvioBackdrop
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.profiles.ProfileRepository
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
