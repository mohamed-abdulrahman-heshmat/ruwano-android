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
        listOf(true, false).forEach { on ->
            com.ruwano.launcher.ui.SmallButton(word, {}, enabled = on)
            com.ruwano.launcher.ui.SmallButton(word, {}, danger = true, enabled = on)
            com.ruwano.launcher.ui.ArrowAction(word, {}, enabled = on)
        }
        com.ruwano.launcher.ui.RuwanoCard {
            com.ruwano.launcher.ui.SwitchRow(word, true, {}, enabled = false)
            com.ruwano.launcher.ui.SwitchRow(word, false, {}, enabled = false)
        }
        com.ruwano.launcher.ui.StatusKind.entries.forEach { kind ->
            com.ruwano.launcher.ui.StatusNote("$word $word $word $word $word $word", kind)
            com.ruwano.launcher.ui.StatusNote(word, kind, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        }
        listOf(true, false, null).forEach { com.ruwano.launcher.ui.StatusMark(it) }
        com.ruwano.launcher.ui.StatusMark(false, optional = true)
    }

    @Config(qualifiers = "w411dp-h2300dp-hdpi")
    @Test
    fun parts() = shot("116-parts") { Parts() }

    @Config(qualifiers = "ar-w411dp-h2300dp-hdpi")
    @Test
    fun partsArabic() = shot("117-parts-ar") { Parts() }

    @Config(qualifiers = "ar-w411dp-h3900dp-hdpi")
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
            val tiles = listOf(
                com.ruwano.launcher.R.drawable.ic_tile_filter,
                com.ruwano.launcher.R.drawable.ic_tile_cover,
                com.ruwano.launcher.R.drawable.ic_tile_support,
            )
            for (id in tiles) picture(id, 48, Modifier.padding(4.dp))
        }
    }

    private val allowed = com.ruwano.launcher.core.NoticeAccess(app = true, reminders = true, alerts = true)

    /** The "Notifications" group of Settings: its two switches. */
    private fun notices(
        name: String,
        access: com.ruwano.launcher.core.NoticeAccess = allowed,
        guardian: Boolean = false,
        waiting: Boolean = false,
        large: Boolean = false,
        off: Boolean = false,
    ) {
        com.ruwano.launcher.data.AppPrefsStore.init(compose.activity)
        com.ruwano.launcher.data.AppPrefsStore.update { it.setOtherNotices(!waiting).setOwnNotices(!off) }
        shot(name) {
            val group = @Composable {
                com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(20.dp)) {
                    com.ruwano.launcher.ui.launcher.OwnNoticesSwitch(if (guardian) ({}) else null, access, if (guardian) ({}) else null)
                    com.ruwano.launcher.ui.CardDivider()
                    com.ruwano.launcher.ui.launcher.OtherNoticesSwitch(access = false, mayBeGreyedOut = true)
                }
            }
            if (large) Large(group) else group()
        }
        com.ruwano.launcher.data.AppPrefsStore.update { it.setOtherNotices(true).setOwnNotices(true) }
    }

    /** Turned off while protection runs: the notice that stays, and the way to Android's page for it. */
    @Test fun noticeStays() = notices("146-notice-stays", allowed.copy(protectionNotice = true), guardian = true, off = true)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun noticeStaysLargeArabic() =
        notices("147-notice-stays-large-ar", allowed.copy(protectionNotice = true), guardian = true, off = true, large = true)

    /** The Guardian's row of an app's menu, with its second line. */
    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun guardianRowArabic() = shot("148-guardian-row-ar") {
        com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(20.dp)) {
            com.ruwano.launcher.ui.launcher.MenuRow(
                androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.menu_guardian_options),
                androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.asks_for_pin),
                {},
            )
        }
    }

    @Test fun noticesSwitches() = notices("128-notices")

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun noticesArabic() = notices("129-notices-ar", allowed.copy(alerts = false))

    @Test fun noticesOff() = notices("130-notices-off", allowed.copy(app = false))

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun noticesOffLargeArabic() = notices("131-notices-off-large-ar", allowed.copy(app = false), large = true)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun noticesGuardianArabic() = notices("132-notices-guardian-ar", guardian = true)

    @Composable
    private fun AlertsQuestion() = androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) {
        com.ruwano.launcher.ui.DialogText(androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.notices_alerts_off_body))
        com.ruwano.launcher.ui.DialogActions(
            androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.notices_alerts_off_confirm), {},
            androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.notices_alerts_keep), {},
            kind = com.ruwano.launcher.ui.DecisionKind.Protect,
        )
    }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun alertsQuestionArabic() = shot("133-alerts-question-ar") { AlertsQuestion() }

    /** Two people to call, as Android's contacts give them: a very long name, and a number in place of a name. */
    private fun people(name: String, second: String, scale: Float, held: Boolean = false) {
        org.robolectric.Shadows.shadowOf(compose.activity.packageManager)
            .addActivityIfNotPresent(android.content.ComponentName("com.whatsapp", "Main"))
        val saved = compose.activity.getSharedPreferences("ruwano_trusted", android.content.Context.MODE_PRIVATE)
        saved.edit().putString("name", "سارة").putString("number", "+201001234567")
            .putString("name2", second).putString("number2", "+201112345678").commit()
        shot(name) {
            val density = androidx.compose.ui.platform.LocalDensity.current.density
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density, scale),
            ) {
                androidx.compose.foundation.layout.Column(Modifier.padding(20.dp)) {
                    com.ruwano.launcher.ui.launcher.TrustedContactCard(callOnly = held)
                }
            }
        }
        saved.edit().clear().commit()
    }

    private val longName = "A neighbor with a very long name from the third floor of the building beside the school"

    @Config(qualifiers = "ar-$SMALL")
    @Test
    fun peopleLongArabic() = people("134-people-long-ar", longName, 1f)

    @Config(qualifiers = SMALL)
    @Test
    fun peopleNumberLarger() = people("135-people-number-13", "+201112345678", 1.3f)

    @Config(qualifiers = "ar-$SMALL")
    @Test
    fun peopleLargeArabic() = people("136-people-20-ar", "+201112345678", 2f)

    @Config(qualifiers = "ar-$SMALL")
    @Test
    fun peopleHeldArabic() = people("137-people-held-ar", longName, 1f, held = true)

    /** A break in the trial: the button that ends it stands away from the emergency call. */
    @Config(qualifiers = "ar-$LONG")
    @Test
    fun breakWholeArabic() = shot("138-break-whole-ar") {
        com.ruwano.launcher.ui.launcher.SupportPage(
            prefs = com.ruwano.launcher.core.AppPrefs(), nowMs = now, onStepAway = {}, onStartCounter = {}, onBack = {},
            bedtime = { com.ruwano.launcher.ui.launcher.StepAwayHeader(untilMs = now + 25 * 60_000L, nowMs = now, lineIndex = 0) },
            bedtimeLink = androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.away_end),
            bedtimeLinkActs = true,
            onEmergency = {},
        )
    }

    /** Settings in the trial. */
    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun settingsTrialArabic() = shot("139-settings-trial-ar") {
        com.ruwano.launcher.ui.launcher.SettingsPage(
            mode = Mode.Test, showIcons = true, onShowIcons = {}, onSupport = {}, onHidden = {}, onHelp = {}, onLanguage = {},
            onPrivacy = {}, onProtection = {}, onReplayTutorial = {}, onBack = {},
        )
    }

    /** The same in full: the group of notifications is under the first ones. */
    @Config(qualifiers = "ar-$LONG")
    @Test
    fun settingsTrialWholeArabic() = shot("140-settings-trial-whole-ar") {
        com.ruwano.launcher.ui.launcher.SettingsPage(
            mode = Mode.Test, showIcons = true, onShowIcons = {}, onSupport = {}, onHidden = {}, onHelp = {}, onLanguage = {},
            onPrivacy = {}, onProtection = {}, onReplayTutorial = {}, onBack = {},
        )
    }

    /** Other apps' notifications turned off, with the access not given yet. */
    @Test fun otherNotices() = notices("141-other-notices-no-access", waiting = true)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun otherNoticesArabic() = notices("142-other-notices-no-access-ar", waiting = true)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun otherNoticesLargeArabic() = notices("143-other-notices-large-ar", waiting = true, large = true)

    /** Approving many apps at once, and the last tip of the tutorial, as their dialogs end. */
    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun approveAllAndLastTipArabic() = shot("145-approve-and-last-tip-ar") {
        androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) {
            com.ruwano.launcher.ui.DialogText(androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.approved_confirm_all_hint))
            com.ruwano.launcher.ui.DialogActions(
                androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.approved_confirm_approve), {},
                androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.cancel), {},
                kind = com.ruwano.launcher.ui.DecisionKind.Protect,
            )
            com.ruwano.launcher.ui.DialogText(androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.tutorial_3))
            com.ruwano.launcher.ui.DialogActions(androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.ready_done), {}, null, {})
        }
    }
}
