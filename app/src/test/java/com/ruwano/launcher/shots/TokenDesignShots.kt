package com.ruwano.launcher.shots

import android.app.Application
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.core.Mode
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pictures of what the design tokens touch most: Settings, breathing, buttons, switches and fields, also in Arabic and in large text. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = PHONE)
class TokenDesignShots : ShotTest() {
    @Composable
    private fun Settings() = com.ruwano.launcher.ui.launcher.SettingsPage(
        mode = Mode.Guardian, showIcons = true, onShowIcons = {}, onSupport = {}, onHidden = {}, onHelp = {}, onLanguage = {},
        onPrivacy = {}, onProtection = {}, onReplayTutorial = {}, onBack = {},
    )

    @Config(qualifiers = LONG)
    @Test
    fun settings() = shot("110-settings") { Settings() }

    @Config(qualifiers = "ar-$LONG")
    @Test
    fun settingsArabic() = shot("111-settings-ar") { Settings() }

    @Config(qualifiers = "ar-$LONG")
    @Test
    fun settingsLargeArabic() = shot("112-settings-large-ar") { Large { Settings() } }

    /** The minute never ends by itself here: the clock stops on its first second. */
    private fun breathing(name: String, large: Boolean) {
        // A dialog is a window of its own and takes the phone's text size, not the page's ([Large] does not reach it).
        if (large) {
            org.robolectric.RuntimeEnvironment.setFontScale(2f)
            compose.activityRule.scenario.recreate()
        }
        compose.mainClock.autoAdvance = false
        shot(name, act = { compose.mainClock.advanceTimeBy(500) }) { com.ruwano.launcher.ui.BreathingDialog({}) }
    }

    @Test fun breathing() = breathing("113-breathing", large = false)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun breathingArabic() = breathing("114-breathing-ar", large = false)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun breathingLargeArabic() = breathing("115-breathing-large-ar", large = true)

    /** Every button at rest and disabled, a switch on and off, and a text field empty, filled and with an error. */
    @Composable
    private fun Parts() = androidx.compose.foundation.layout.Column(
        Modifier.padding(20.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        val word = androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.settings_title)
        listOf(true, false).forEach { on ->
            com.ruwano.launcher.ui.PrimaryButton(word, enabled = on, onClick = {})
            com.ruwano.launcher.ui.TonalButton(word, enabled = on, onClick = {})
            com.ruwano.launcher.ui.DangerButton(word, enabled = on, onClick = {})
        }
        com.ruwano.launcher.ui.RuwanoCard {
            com.ruwano.launcher.ui.SwitchRow(word, true, {})
            com.ruwano.launcher.ui.CardDivider()
            com.ruwano.launcher.ui.SwitchRow(word, false, {})
        }
        com.ruwano.launcher.ui.SegmentedChoice(listOf(word, word), 0, {})
        val hint = @Composable { androidx.compose.material3.Text(word) }
        val wide = Modifier.fillMaxWidth()
        com.ruwano.launcher.ui.RuwanoTextField("", {}, wide, placeholder = hint, singleLine = true)
        com.ruwano.launcher.ui.RuwanoTextField(word, {}, wide, singleLine = true)
        com.ruwano.launcher.ui.RuwanoTextField(word, {}, wide, singleLine = true, isError = true)
        com.ruwano.launcher.ui.TextAction(word) {}
    }

    @Config(qualifiers = "w411dp-h1400dp-xhdpi")
    @Test
    fun parts() = shot("116-parts") { Parts() }

    @Config(qualifiers = "ar-w411dp-h1400dp-xhdpi")
    @Test
    fun partsArabic() = shot("117-parts-ar") { Parts() }

    @Config(qualifiers = "ar-w411dp-h2400dp-hdpi")
    @Test
    fun partsLargeArabic() = shot("118-parts-large-ar") { Large { Parts() } }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun homeLargeArabic() = shot("119-home-large-ar") { Large { Home() } }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun pinArabic() = shot("120-pin-ar") { Pin() }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun pinLargeArabic() = shot("121-pin-large-ar") { Large { Pin() } }

    @Config(qualifiers = "ar-$SMALL")
    @Test
    fun pinSmallArabic() = shot("122-pin-small-ar") { Pin() }

    @Config(qualifiers = "ar-$SMALL")
    @Test
    fun pinSmallLargeArabic() = shot("123-pin-small-large-ar") { Large { Pin() } }

    @Composable
    private fun FullHome() = com.ruwano.launcher.HomeScreen(
        nowMs = now, favorites = eightFavorites, onOpenApp = {}, onLongPressApp = {}, onOpenList = {}, onOpenSettings = {},
        showAllApps = true, onSupport = {},
    )

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun homeFullArabic() = shot("124-home-full-ar") { FullHome() }

    @Config(qualifiers = "ar-$SMALL")
    @Test
    fun homeFullSmallArabic() = shot("125-home-full-small-ar") { FullHome() }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun breakLargeArabic() = shot("126-break-large-ar") {
        Large {
            androidx.compose.foundation.layout.Column {
                com.ruwano.launcher.ui.launcher.StepAwayHeader(untilMs = now + 125 * 60_000L, nowMs = now, lineIndex = 0)
            }
        }
    }

    /** The icons as Android reads them: the app icon's layers cut round, then the one-color shapes small and large. */
    @Test fun icons() = shot("127-icons") {
        @Composable
        fun picture(id: Int, size: Int, modifier: Modifier = Modifier) = androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(id),
            contentDescription = null,
            modifier = modifier.size(size.dp),
        )
        androidx.compose.foundation.layout.Column(Modifier.padding(20.dp)) {
            androidx.compose.foundation.layout.Box(Modifier.size(108.dp).clip(androidx.compose.foundation.shape.CircleShape)) {
                picture(com.ruwano.launcher.R.drawable.ic_launcher_background, 108)
                picture(com.ruwano.launcher.R.drawable.ic_launcher_foreground, 108)
            }
            picture(com.ruwano.launcher.R.drawable.ic_launcher_monochrome, 108)
            picture(com.ruwano.launcher.R.drawable.ic_brand_mark, 56)
            for (size in listOf(18, 24, 48, 96)) picture(com.ruwano.launcher.R.drawable.ic_notification, size, Modifier.padding(4.dp))
        }
    }
}
