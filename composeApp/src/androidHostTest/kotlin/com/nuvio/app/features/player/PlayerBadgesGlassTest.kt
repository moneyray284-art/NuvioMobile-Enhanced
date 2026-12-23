package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.streams.StreamBadge
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w844dp-h390dp-mdpi")
class PlayerBadgesGlassTest {
    @get:Rule val compose = createComposeRule()

    private val badges = listOf("4K", "Atmos").map {
        StreamBadge(name = it, imageURL = "https://example.com/$it.png", tagColor = "#80000000", tagStyle = "filled")
    }

    /** Glass behind the row added space around the badges, so the row was larger than its badges. */
    @Test
    fun theRowAddsNoGlassAroundBadgesThatHaveTheirOwn() {
        var glass by mutableStateOf(false)
        var size = IntSize.Zero
        compose.setContent {
            CompositionLocalProvider(LocalPlayerControlGlassEnabled provides glass) {
                Box(Modifier.size(600.dp, 200.dp)) {
                    PlayerBadges(badges = badges, modifier = Modifier.onSizeChanged { size = it })
                }
            }
        }
        compose.waitForIdle()
        val withoutGlass = size
        assertEquals(17, withoutGlass.height)

        compose.runOnUiThread { glass = true }
        compose.waitForIdle()
        assertEquals(withoutGlass, size)
    }
}
