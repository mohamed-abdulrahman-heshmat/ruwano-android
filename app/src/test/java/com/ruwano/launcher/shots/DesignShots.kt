package com.ruwano.launcher.shots

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.ruwano.launcher.HomeScreen
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.ProtectionStatus
import com.ruwano.launcher.core.Reason
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.core.SetupFlow
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.ui.ProtectionUi
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoTheme
import com.ruwano.launcher.ui.launcher.ReadyItem
import com.ruwano.launcher.ui.launcher.ReadyPage
import com.ruwano.launcher.ui.launcher.SettingsPage
import com.ruwano.launcher.ui.launcher.StepAwayPage
import com.ruwano.launcher.ui.launcher.SupportPage
import com.ruwano.launcher.ui.protection.PinPromptScreen
import com.ruwano.launcher.ui.protection.ProtectionActions
import com.ruwano.launcher.ui.protection.ProtectionScreen
import com.ruwano.launcher.ui.setup.SetupScreen
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the main screens to PNG files for design review (no device needed). Runs only with
 * `-Pruwano.shots=true`; the "Design screenshots" workflow publishes the pictures.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = PHONE)
class DesignShots {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun onlyWhenAsked() = assumeTrue(System.getProperty("ruwano.shots") == "true")

    private val now = 1_763_900_000_000L

    private val favorites = listOf(
        AppInfo("Phone", "com.android.dialer", essential = true),
        AppInfo("Messages", "com.google.android.apps.messaging"),
        AppInfo("Camera", "com.android.camera", essential = true),
        AppInfo("Maps", "com.google.android.apps.maps"),
        AppInfo("Quran", "com.quran.labs"),
        AppInfo("Calendar", "com.google.android.calendar"),
    )

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            RuwanoTheme { Box(Modifier.fillMaxSize().background(RuwanoBlack)) { content() } }
        }
        compose.waitForIdle()
        // Drawn in software straight from the window: PixelCopy (captureToImage) never answers under Robolectric.
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File(System.getProperty("ruwano.shotsDir") ?: "build/design-shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable
    private fun Home(health: ProtectionStatus, guard: UninstallGuard, homeNotice: Boolean = false) = HomeScreen(
        nowMs = now,
        showHomeNotice = homeNotice,
        removal = RemovalStatus.NotStarted,
        health = health,
        favorites = favorites,
        onOpenApp = {},
        onLongPressApp = {},
        onOpenList = {},
        onOpenSettings = {},
        onOpenProtection = {},
        onOpenFinish = {},
        onKeepProtection = {},
        guard = guard,
        newAppsWaiting = false,
        onEnableGuard = {},
        guardStuck = false,
        onFixVpn = {},
        onRequestHome = {},
    )

    @Test fun home() = shot("01-home") { Home(ProtectionStatus.Active, UninstallGuard.Admin) }

    @Test fun homeAttention() = shot("02-home-attention") {
        Home(ProtectionStatus.NeedsAttention(listOf(Reason.VpnStopped)), UninstallGuard.Off, homeNotice = true)
    }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun homeArabic() = shot("03-home-ar") { Home(ProtectionStatus.Active, UninstallGuard.Admin) }

    @Test fun appList() = shot("04-app-list") {
        com.ruwano.launcher.AppListScreen(
            apps = favorites.sortedBy { it.label } + listOf(AppInfo("Settings", "com.android.settings"), AppInfo("YouTube", "y")),
            recent = listOf(AppInfo("Notes", "notes")),
            loading = false,
            loadError = null,
            onRetry = {},
            mode = Mode.SelfLock,
            onOpenApp = {},
            onLongPressApp = {},
            onSettings = {},
            onOpenProtection = {},
        )
    }

    @Test fun settings() = shot("05-settings") {
        SettingsPage(
            mode = Mode.SelfLock, dnsEnabled = true, dnsRunning = true, dnsReachable = true, lookupsBypass = false,
            showIcons = false, onShowIcons = {}, onTurnOnDns = {}, onSupport = {}, onHidden = {}, onHelp = {},
            onLanguage = {}, onPrivacy = {}, onProtection = {}, onReplayTutorial = {}, onBack = {},
        )
    }

    @Test fun support() = shot("06-support") {
        SupportPage(prefs = AppPrefs(), nowMs = now, onStepAway = {}, onStartCounter = {}, onResetCounter = {}, onBack = {})
    }

    @Test fun setup() = shot("07-setup") {
        SetupScreen(ProtectionUi(setup = SetupFlow.initial().copy(mode = Mode.SelfLock)), onEvent = {})
    }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun setupArabic() = shot("08-setup-ar") {
        SetupScreen(ProtectionUi(setup = SetupFlow.initial().copy(mode = Mode.Guardian)), onEvent = {})
    }

    @Test fun pin() = shot("09-pin") {
        PinPromptScreen(ProtectionUi(pinEntry = "123"), onDigit = {}, onDelete = {}, onSubmit = {}, onForgot = {}, onBack = {})
    }

    @Test fun ready() = shot("11-ready") {
        ReadyPage(
            items = listOf(
                ReadyItem("Ruwano is your Home app", "Ruwano is not your Home app", ok = true, fix = {}),
                ReadyItem("Uninstall protection is on", "Uninstall protection is off", ok = false, fix = {}),
                ReadyItem("Website filter is on", "Website filter is off", ok = false, fix = {}, optional = true),
            ),
            onDone = {},
        )
    }

    @Test fun protection() = shot("12-protection") {
        ProtectionScreen(
            ProtectionUi(mode = Mode.SelfLock),
            ProtectionActions(
                onSwitchToGuardian = {}, onSwitchToSelfLock = {}, onChangePin = {}, onTurnOff = {}, onCancelTurnOff = {},
                onFinish = {}, onApproved = {}, onBack = {}, guard = UninstallGuard.Admin, onEnableGuard = {},
            ),
        )
    }

    @Test fun setupTest() = shot("13-setup-test") {
        SetupScreen(ProtectionUi(setup = SetupFlow.initial().copy(mode = Mode.Test)), onEvent = {})
    }

    @Test fun protectionTest() = shot("14-protection-test") {
        ProtectionScreen(
            ProtectionUi(mode = Mode.Test),
            ProtectionActions(
                onSwitchToGuardian = {}, onSwitchToSelfLock = {}, onChangePin = {}, onTurnOff = {}, onCancelTurnOff = {},
                onFinish = {}, onApproved = {}, onBack = {}, guard = UninstallGuard.Admin, onEnableGuard = {},
            ),
        )
    }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun protectionTestArabic() = shot("15-protection-test-ar") {
        ProtectionScreen(
            ProtectionUi(mode = Mode.Test),
            ProtectionActions(
                onSwitchToGuardian = {}, onSwitchToSelfLock = {}, onChangePin = {}, onTurnOff = {}, onCancelTurnOff = {},
                onFinish = {}, onApproved = {}, onBack = {}, guard = UninstallGuard.Admin, onEnableGuard = {},
            ),
        )
    }

    @Test fun stepAway() = shot("10-step-away") {
        StepAwayPage(untilMs = now + 25 * 60_000L, nowMs = now, onPhone = {}, onCamera = {}, onSettings = {})
    }
}

private const val PHONE = "w411dp-h891dp-xxhdpi"
