package com.nuvio.app.features.profiles

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.nuvio
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfileAvatarBorderColorTest {
    @get:Rule
    val compose = createComposeRule()

    private val avatarColor = Color(0xFF1688FF)
    private val override = Color(0xFFEC35F4)
    private val selected = mutableStateOf(false)
    private val iconColorOverride = mutableStateOf<Color?>(null)
    private var selectedBorderColor = Color.Unspecified

    @Test
    fun selectedProfileRingKeepsThemeColorWithAnOverride() {
        showAvatar(isSelected = true, colorOverride = override)
        assertRing(selectedBorderColor)
    }

    @Test
    fun overrideAppliesToTheRingWhenUnselected() {
        showAvatar(isSelected = false, colorOverride = override)
        assertRing(override)
    }

    @Test
    fun profileRingKeepsExistingColorsWhenOverrideIsDisabled() {
        showAvatar(isSelected = true, colorOverride = null)
        assertRing(selectedBorderColor)

        compose.runOnIdle { selected.value = false }
        assertRing(avatarColor.copy(alpha = 0.5f))
    }

    private fun showAvatar(isSelected: Boolean, colorOverride: Color?) {
        selected.value = isSelected
        iconColorOverride.value = colorOverride
        compose.setContent {
            NuvioTheme {
                selectedBorderColor = MaterialTheme.nuvio.colors.borderSelected
                CompositionLocalProvider(LocalDensity provides Density(DENSITY)) {
                    Box(Modifier.background(Color.Black).testTag("avatar")) {
                        ActiveProfileMiniAvatar(
                            profile = NuvioProfile(name = "Test", avatarColorHex = "#1688FF"),
                            avatars = emptyList(),
                            selected = selected.value,
                            size = 28,
                            iconColorOverride = iconColorOverride.value,
                        )
                    }
                }
            }
        }
    }

    // The ring is drawn over the tinted avatar background, which sits on black here.
    private fun assertRing(color: Color) {
        val expected = color.compositeOver(avatarColor.copy(alpha = 0.15f).compositeOver(Color.Black))
        val pixels = compose.onNodeWithTag("avatar").captureToImage().toPixelMap()
        val actual = pixels[pixels.width / 2, DENSITY.toInt() / 2]
        val difference = maxOf(
            abs(expected.red - actual.red),
            abs(expected.green - actual.green),
            abs(expected.blue - actual.blue),
        )
        assertTrue(difference < 0.02f, "expected a ring of $expected but it was $actual")
    }

    private companion object {
        const val DENSITY = 4f
    }
}
