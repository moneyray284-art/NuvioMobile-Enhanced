package com.nuvio.app.features.streams

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w932dp-h430dp-land")
class StreamCardSideBySideTest {
    @get:Rule
    val compose = createComposeRule()

    private val stream = StreamItem(
        name = "1080p TB Instant",
        description = "Show S06 E18\nWEB-DL AVC\n\nDD+ 5.1\n3.85 GB\nSOURCE: Example",
        url = "https://example.com/video.mp4",
        addonName = "Private Instance",
        addonId = "private",
    )

    private fun setCards(stream: StreamItem) {
        compose.setContent {
            NuvioTheme {
                Column(modifier = Modifier.width(484.dp)) {
                    listOf(true, false).forEach { sideBySide ->
                        Box(modifier = Modifier.testTag("card-$sideBySide")) {
                            StreamCard(
                                stream = if (sideBySide) stream else stream.copy(name = "Other", addonName = "Other addon"),
                                enabled = true,
                                appendInstantServiceToDefaultName = false,
                                showFileSizeBadges = false,
                                showAddonLogo = true,
                                badgePlacement = StreamBadgePlacement.BOTTOM,
                                onClick = {},
                                isCurrent = sideBySide,
                                currentLabel = "Playing",
                                sideBySide = sideBySide,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun linesShareRowsAndTheAddonSitsNextToTheName() {
        setCards(stream)

        val first = compose.onNodeWithText("Show S06 E18", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val second = compose.onNodeWithText("WEB-DL AVC", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(first.top, second.top)
        assertTrue(second.left > first.right)
        compose.onNodeWithText("SOURCE: Example", useUnmergedTree = true).assertExists()

        val name = compose.onNodeWithText("1080p TB Instant", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val addon = compose.onNodeWithText("Private Instance", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(addon.top < name.bottom && addon.bottom > name.top)
        assertTrue(addon.bottom <= first.top)

        val compact = compose.onNodeWithTag("card-true").getUnclippedBoundsInRoot()
        val stacked = compose.onNodeWithTag("card-false").getUnclippedBoundsInRoot()
        assertTrue(compact.bottom - compact.top < stacked.bottom - stacked.top)
    }

    @Test
    fun aLineWiderThanTheCardWrapsInsideIt() {
        val long = "A very long release name ".repeat(8).trim()
        setCards(stream.copy(description = "$long\nDD+ 5.1"))

        val card = compose.onNodeWithTag("card-true").getUnclippedBoundsInRoot()
        val line = compose.onAllNodesWithText(long, useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot()
        assertTrue(line.right <= card.right)
        assertTrue(line.bottom - line.top > 30.dp)
    }

    @Test
    fun blankLinesAreLeftOut() {
        assertEquals(listOf("One", "Two"), streamSubtitleParts("One\n\n  Two \r\n"))
    }
}
