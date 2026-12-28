package com.nuvio.app.features.settings

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.memory.PlaybackActivity
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.NuvioToastController
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w393dp-h852dp-mdpi")
class ProfileRewardsUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val levelTitle = "Marathoner level 4!"
    private var episodes = 100

    @BeforeTest
    fun initialize() {
        val context = RuntimeEnvironment.getApplication()
        ThemeSettingsStorage.initialize(context)
        ProfileWatchRecordStorage.initialize(context)
        ProfilePinnedFavoritesStorage.initialize(context)
        clearProfileHighlights()
        ProfileWatchRecordRepository.rememberBadges(1, milestones())
    }

    @AfterTest
    fun clear() {
        while (PlaybackActivity.isActive) PlaybackActivity.exit()
        NuvioToastController.currentToast.value?.let { toast -> NuvioToastController.dismiss(toast.id) }
        clearProfileHighlights()
    }

    private fun milestones() = ProfileMilestoneKind.entries.map { kind ->
        when (kind) {
            ProfileMilestoneKind.Marathoner -> ProfileMilestone(kind, episodes)
            ProfileMilestoneKind.Explorer -> ProfileMilestone(kind, 20)
            else -> ProfileMilestone(kind, 1)
        }
    }

    private fun record() = ProfileWatchRecordRepository.records.value.getValue(1)

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        NuvioTheme { Box(Modifier.fillMaxSize()) { content() } }
    }

    private fun showHost() = show {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            ProfileLevelUpHost(
                profileId = 1,
                isReady = true,
                watch = { profileId ->
                    ProfileLevelUps.watch(profileId, activity = MutableStateFlow(ProfileActivity()), milestonesNow = { milestones() })
                    awaitCancellation()
                },
            )
        }
    }

    @Test
    fun aNewLevelWaitsForTheVideoAndOpensItsBadge() {
        PlaybackActivity.enter()
        episodes = 500
        showHost()
        compose.mainClock.advanceTimeBy(6_000)
        compose.onNodeWithText(levelTitle).assertDoesNotExist()
        compose.runOnIdle { PlaybackActivity.exit() }
        compose.waitUntilAtLeastOneExists(hasText(levelTitle), 10_000)
        compose.onNodeWithText("500 episodes watched").assertExists()
        compose.onNodeWithText(levelTitle).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Levels you earn stay yours"), 5_000)
        assertNull(ProfileLevelUps.pending.value)
    }

    @Test
    fun aSwipeUpHidesTheLevel() {
        episodes = 500
        showHost()
        compose.waitUntilAtLeastOneExists(hasText(levelTitle), 10_000)
        compose.onNodeWithText(levelTitle).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, -8f), delayMillis = 16) }
            up()
        }
        compose.waitUntilDoesNotExist(hasText(levelTitle), 1_500)
        compose.onNodeWithText("Levels you earn stay yours").assertDoesNotExist()
    }

    @Test
    fun theLevelGoesByItself() {
        episodes = 500
        showHost()
        compose.waitUntilAtLeastOneExists(hasText(levelTitle), 10_000)
        compose.mainClock.advanceTimeBy(7_000)
        compose.waitUntilDoesNotExist(hasText(levelTitle), 5_000)
        assertNull(ProfileLevelUps.pending.value)
    }

    @Test
    fun aFoundSecretIsShownOnceAndClosesAnywhere() {
        ProfileWatchRecordRepository.findSecret(1, ProfileSecretBadge.OneSitting)
        showHost()
        compose.waitUntilAtLeastOneExists(hasText("Secret badge found!"), 5_000)
        compose.onNodeWithText("You finished a whole season in one day").assertExists()
        compose.onNodeWithText("Secret badge found!").performTouchInput { click() }
        compose.waitUntilDoesNotExist(hasText("Secret badge found!"), 5_000)
        assertEquals(emptySet(), record().newSecrets)
        assertEquals(setOf(ProfileSecretBadge.OneSitting), record().secrets)
        assertNull(record().frame)
    }

    @Test
    fun theRainbowFrameIsPutOnRightAway() {
        ProfileWatchRecordRepository.findSecret(1, ProfileSecretBadge.Sunrise)
        showHost()
        compose.waitUntilAtLeastOneExists(hasText("Wear its rainbow frame"), 5_000)
        compose.onNodeWithText("Wear its rainbow frame").performScrollTo().performClick()
        compose.waitUntilDoesNotExist(hasText("Secret badge found!"), 5_000)
        assertEquals(ProfileAvatarFrame.Secret, record().frame)
    }

    @Test
    fun theWeekendBadgeCountsTheWeekendGoingOnNow() {
        show {
            ProfileMilestoneSheet(
                milestone = ProfileMilestone(ProfileMilestoneKind.WeekendBinge, current = 5, earned = 19),
                isTablet = false,
                wornFrame = null,
                onWearFrame = {},
                onDismiss = {},
            )
        }
        compose.waitUntilAtLeastOneExists(hasText("Level 4 of 5"), 5_000)
        compose.onNodeWithText("This weekend: 5 / 24").assertExists()
        compose.onNodeWithText("Marking it as watched does not count", substring = true).assertExists()
    }

    @Test
    fun onlyFinishedBadgesGiveAFrame() {
        var worn by mutableStateOf<ProfileAvatarFrame?>(null)
        var shape by mutableStateOf(ProfileFrameShape.Wave)
        var opened: ProfileMilestoneKind? = null
        show {
            ProfileFramesSheet(
                look = ProfileAvatarLook("Sam", imageUrl = null, color = Color.Red, backgroundColor = Color.Red),
                milestones = milestones(),
                hasSecretFrame = false,
                wornFrame = worn,
                shape = shape,
                isTablet = false,
                onWearFrame = { frame -> worn = frame },
                onShapeChange = { choice -> shape = choice },
                onLockedClick = { milestone -> opened = milestone.kind },
                onDismiss = {},
            )
        }
        compose.waitUntilAtLeastOneExists(hasText("Avatar frame"), 5_000)
        compose.onNodeWithText("Secret").assertDoesNotExist()
        compose.onAllNodesWithText("Unlocked").assertCountEquals(1)
        compose.onNodeWithText("Explorer").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(ProfileAvatarFrame.Badge(ProfileMilestoneKind.Explorer), worn)
        compose.onNode(hasText("Explorer") and hasText("Wearing")).assertIsSelected()
        // Another look keeps the frame that is worn.
        compose.onNodeWithText("Wave").assertIsSelected()
        compose.onNodeWithText("Laurel").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(ProfileFrameShape.Laurel, shape)
        compose.onNodeWithText("Laurel").assertIsSelected()
        compose.onNode(hasText("Explorer") and hasText("Wearing")).assertIsSelected()
        compose.onNodeWithText("2 of 7").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(ProfileMilestoneKind.Marathoner, opened)
        assertEquals(ProfileAvatarFrame.Badge(ProfileMilestoneKind.Explorer), worn)
        compose.onNodeWithText("None").performScrollTo().performClick()
        compose.waitForIdle()
        assertNull(worn)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun onlyTheBadgeOfTheWornFrameTwinkles() {
        compose.mainClock.autoAdvance = false
        show {
            Column {
                listOf(true, false).forEach { isWorn ->
                    ProfileBadgeEmblem(
                        milestone = ProfileMilestone(ProfileMilestoneKind.Explorer, 20),
                        size = 68.dp,
                        modifier = Modifier.testTag("worn $isWorn"),
                        isWorn = isWorn,
                    )
                }
            }
        }
        fun pixels(tag: String) = compose.onNodeWithTag(tag).captureToImage().toPixelMap().buffer.toList()
        compose.mainClock.advanceTimeBy(100)
        val (worn, other) = listOf("worn true", "worn false").map(::pixels)
        compose.mainClock.advanceTimeBy(900)
        assertNotEquals(worn, pixels("worn true"))
        assertEquals(other, pixels("worn false"))
    }

    @Test
    fun hiddenBadgesGiveNothingAway() {
        val clicks = mutableListOf<ProfileSecretBadge?>()
        show {
            ProfileMilestonesRow(
                milestones = milestones(),
                onMilestoneClick = {},
                foundSecrets = setOf(ProfileSecretBadge.TimeWarp),
                onSecretClick = { secret -> clicks += secret },
            )
        }
        compose.onAllNodesWithText("???").assertCountEquals(3)
        compose.onNodeWithText("Sunrise").assertDoesNotExist()
        // One line of cards, whatever is written on them.
        val heights = listOf(hasText("Time Warp"), hasText("Marathoner"), hasText("???")).map { card ->
            compose.onAllNodes(card and hasClickAction()).onFirst().getUnclippedBoundsInRoot().let { it.bottom - it.top }
        }
        assertEquals(1, heights.toSet().size, "$heights")
        compose.onNodeWithText("Time Warp").performClick()
        compose.onAllNodesWithText("???")[2].performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf(ProfileSecretBadge.TimeWarp, null), clicks)
    }
}
