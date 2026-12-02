package com.ruwano.launcher.shots

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.HomeScreen
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.core.SetupFlow
import com.ruwano.launcher.core.SetupStep
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.ui.ProtectionUi
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoTheme
import com.ruwano.launcher.ui.launcher.ReadyItem
import com.ruwano.launcher.ui.launcher.ReadyPage
import com.ruwano.launcher.ui.launcher.SettingsPage
import com.ruwano.launcher.ui.launcher.StepAwayPage
import com.ruwano.launcher.ui.launcher.SupportPage
import com.ruwano.launcher.ui.protection.FinishRemovalScreen
import com.ruwano.launcher.ui.protection.ForgotPinScreen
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
    private fun Home() = HomeScreen(
        nowMs = now,
        favorites = favorites,
        onOpenApp = {},
        onLongPressApp = {},
        onOpenList = {},
        onOpenSettings = {},
    )

    @Test fun home() = shot("01-home") { Home() }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun homeArabic() = shot("03-home-ar") { Home() }

    @Test fun appList() = shot("04-app-list") {
        com.ruwano.launcher.AppListScreen(
            apps = favorites.sortedBy { it.label } + listOf(AppInfo("Settings", "com.android.settings"), AppInfo("YouTube", "y")),
            recent = listOf(AppInfo("Notes", "notes")),
            loading = false,
            loadError = null,
            mode = Mode.SelfLock,
            onOpenApp = {},
            onLongPressApp = {},
            onSettings = {},
            onOpenProtection = {},
        )
    }

    @Test fun settings() = shot("05-settings") {
        SettingsPage(
            mode = Mode.SelfLock,
            showIcons = false, onShowIcons = {}, onSupport = {}, onHidden = {}, onHelp = {},
            onLanguage = {}, onPrivacy = {}, onProtection = {}, onReplayTutorial = {}, onBack = {},
        )
    }

    @Test fun support() = shot("06-support") {
        SupportPage(prefs = AppPrefs(), nowMs = now, onStepAway = {}, onStartCounter = {}, onBack = {})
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

    private fun actions() = ProtectionActions(
        onSwitchToGuardian = {}, onSwitchToSelfLock = {}, onChangePin = {}, onTurnOff = {}, onCancelTurnOff = {},
        onFinish = {}, onApproved = {}, onBack = {}, guard = UninstallGuard.Admin, onEnableGuard = {},
    )

    @Test fun setupRecapChild() = shot("20-setup-recap-child") {
        SetupScreen(ProtectionUi(setup = SetupFlow.initial().copy(step = SetupStep.Recap, mode = Mode.Guardian)), onEvent = {})
    }

    @Test fun setupRecapMe() = shot("21-setup-recap-me") {
        SetupScreen(ProtectionUi(setup = SetupFlow.initial().copy(step = SetupStep.Recap, mode = Mode.SelfLock)), onEvent = {})
    }

    @Test fun setupCreatePin() = shot("22-setup-create-pin") {
        SetupScreen(ProtectionUi(setup = SetupFlow.initial().copy(step = SetupStep.CreatePin, mode = Mode.Guardian, first = "123")), onEvent = {})
    }

    @Test fun setupConfirmPin() = shot("23-setup-confirm-pin") {
        SetupScreen(
            ProtectionUi(setup = SetupFlow.initial().copy(step = SetupStep.ConfirmPin, mode = Mode.Guardian, first = "1234", second = "12")),
            onEvent = {},
        )
    }

    @Test fun forgotPinCounting() = shot("24-forgot-pin-counting") {
        ForgotPinScreen(ProtectionUi(mode = Mode.Guardian, removal = RemovalStatus.Counting(30 * 3_600_000L)), onConfirm = {}, onKeep = {}, onBack = {})
    }

    @Test fun forgotPinFresh() = shot("25-forgot-pin") {
        ForgotPinScreen(ProtectionUi(mode = Mode.Guardian), onConfirm = {}, onKeep = {}, onBack = {})
    }

    @Test fun finishRemoval() = shot("26-finish-removal") {
        FinishRemovalScreen(ProtectionUi(mode = Mode.Guardian, removal = RemovalStatus.Eligible), onFinish = {}, onBack = {})
    }

    @Test fun protectionChild() = shot("27-protection-child") {
        ProtectionScreen(ProtectionUi(mode = Mode.Guardian, guardOn = true), actions())
    }

    @Test fun protectionChildCounting() = shot("28-protection-child-counting") {
        ProtectionScreen(ProtectionUi(mode = Mode.Guardian, removal = RemovalStatus.Counting(30 * 3_600_000L)), actions())
    }

    @Test fun pinWrong() = shot("29-pin-wrong") {
        PinPromptScreen(
            ProtectionUi(pinEntry = "1234", pinError = com.ruwano.launcher.ui.PinError.Wrong),
            onDigit = {}, onDelete = {}, onSubmit = {}, onForgot = {}, onBack = {},
        )
    }

    /** Home before any favorite: the handle at the bottom is the only way to the apps a first look can see. */
    @Test fun homeEmpty() = shot("02-home-empty") {
        HomeScreen(nowMs = now, favorites = emptyList(), onOpenApp = {}, onLongPressApp = {}, onOpenList = {}, onOpenSettings = {})
    }

    /**
     * The decision dialog's content as it sits in the dialog (a Robolectric window capture does not include dialog
     * windows): a plain one and the coral one that turns protection down.
     */
    @Test fun dialogs() = shot("30-dialogs") {
        androidx.compose.foundation.layout.Column(
            Modifier.padding(24.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(24.dp),
        ) {
            listOf(false, true).forEach { danger ->
                androidx.compose.foundation.layout.Column(
                    Modifier
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .background(com.ruwano.launcher.ui.RuwanoSurface)
                        .padding(24.dp),
                ) {
                    androidx.compose.material3.Text(
                        if (danger) "Turn off protection?" else "Start a 30-minute break?",
                        style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                        color = com.ruwano.launcher.ui.RuwanoWhite,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 16.dp))
                    com.ruwano.launcher.ui.DialogText(
                        if (danger) "Turning off waits 48 hours." else "Until it ends only Phone, Camera and Settings open.",
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 24.dp))
                    com.ruwano.launcher.ui.DialogActions(
                        if (danger) "Start the wait" else "Start the break",
                        {},
                        if (danger) "Keep protection on" else "Cancel",
                        {},
                        danger = danger,
                    )
                }
            }
        }
    }
}

private const val PHONE = "w411dp-h891dp-xxhdpi"
