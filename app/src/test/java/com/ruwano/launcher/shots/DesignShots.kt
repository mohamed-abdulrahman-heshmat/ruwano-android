package com.ruwano.launcher.shots

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
import com.ruwano.launcher.ui.RuwanoSurfaceScreen
import com.ruwano.launcher.ui.RuwanoTheme
import com.ruwano.launcher.ui.launcher.ReadyItem
import com.ruwano.launcher.ui.launcher.ReadyPage
import com.ruwano.launcher.ui.launcher.StepAwayHeader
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

    private fun shot(name: String, act: () -> Unit = {}, content: @Composable () -> Unit) {
        compose.setContent {
            RuwanoTheme { Box(Modifier.fillMaxSize().background(RuwanoSurfaceScreen)) { content() } }
        }
        compose.waitForIdle()
        act()
        compose.waitForIdle()
        // Drawn in software straight from the window: PixelCopy (captureToImage) never answers under Robolectric.
        // A page that is a dialog is a window of its own: the last one opened is the one on top.
        val view = (org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window ?: compose.activity.window).decorView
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

    @Test fun support() = shot("06-support") {
        SupportPage(prefs = AppPrefs(), nowMs = now, onStepAway = {}, onStartCounter = {}, onBack = {})
    }

    /** Just for today with the person's note and two people to call. */
    private fun supportFull(name: String, large: Boolean) {
        val c = compose.activity
        val ar = name.endsWith("-ar")
        val people = c.getSharedPreferences("ruwano_trusted", android.content.Context.MODE_PRIVATE)
        com.ruwano.launcher.data.NoteStore.save(c, if (ar) "من أجل أهلي ونفسي." else "For my family, and for myself.", byGuardian = false)
        people.edit().putString("name", if (ar) "سارة" else "Sara").putString("number", "+201001234567")
            .putString("name2", if (ar) "عمر" else "Omar").putString("number2", "+201112345678").commit()
        shot(name) {
            val page = @Composable { SupportPage(prefs = AppPrefs(), nowMs = now, onStepAway = {}, onStartCounter = {}, onBack = {}) }
            if (large) Large(page) else page()
        }
        com.ruwano.launcher.data.NoteStore.save(c, "", byGuardian = false)
        people.edit().clear().commit()
    }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun supportFullArabic() = supportFull("84-support-full-ar", large = false)

    @Config(qualifiers = "ar-$LONG")
    @Test
    fun supportWholeArabic() = supportFull("107-support-whole-ar", large = false)

    /** WhatsApp is on the phone: a second button beside Call. */
    private fun withWhatsApp() {
        org.robolectric.Shadows.shadowOf(compose.activity.packageManager).addActivityIfNotPresent(android.content.ComponentName("com.whatsapp", "Main"))
    }

    @Config(qualifiers = LONG)
    @Test
    fun supportWhole() {
        withWhatsApp()
        supportFull("108-support-whole", large = false)
    }

    @Config(qualifiers = "ar-$LONG")
    @Test
    fun supportWholeLargeArabic() {
        withWhatsApp()
        supportFull("109-support-whole-large-ar", large = true)
    }

    @Config(qualifiers = LONG)
    @Test
    fun supportFullLarge() = supportFull("85-support-full-large", large = true)

    /** What covers a screen that Ruwano cannot see, on a phone with three buttons at the bottom. */
    private fun unseen(name: String) = shot(name) {
        val page = androidx.compose.runtime.remember { com.ruwano.launcher.data.screen.UnseenPage(compose.activity) }
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            page.set(size.width.toInt(), size.height.toInt(), bar = (48 * density).toInt())
            drawContext.canvas.nativeCanvas.let(page::draw)
        }
    }

    @Test fun unseenScreen() = unseen("89-unseen")

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun unseenScreenArabic() = unseen("90-unseen-ar")

    /** The WhatsApp channel in Settings: the row, then what a tap says with and without a link. */
    private fun channel(name: String, address: String?, tap: Boolean) = shot(name, act = {
        val row = compose.onNodeWithText(compose.activity.getString(com.ruwano.launcher.R.string.channel_title)).performScrollTo()
        if (tap) row.performClick()
        compose.waitForIdle()
    }) {
        com.ruwano.launcher.ui.launcher.SettingsPage(
            mode = Mode.Test, showIcons = false, onShowIcons = {}, onSupport = {}, onHidden = {}, onHelp = {}, onLanguage = {},
            onPrivacy = {}, onProtection = {}, onReplayTutorial = {}, onBack = {}, channelAddress = address,
        )
    }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun channelRowArabic() = channel("86-channel-row-ar", null, tap = false)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun channelNoneArabic() = channel("87-channel-none-ar", null, tap = true)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun channelNoticeArabic() = channel("88-channel-notice-ar", "https://whatsapp.com/channel/abc", tap = true)

    /** The day counter on its own page: a long run after an earlier one. */
    private fun counter(name: String, prefs: AppPrefs) = shot(name, act = {
        compose.onNodeWithText(compose.activity.getString(com.ruwano.launcher.R.string.counter_title)).performScrollTo().performClick()
        compose.waitForIdle()
    }) { SupportPage(prefs = prefs, nowMs = now, onStepAway = {}, onStartCounter = {}, onBack = {}) }

    private fun daysAgo(days: Int) = now - days * 86_400_000L

    @Test fun counterNextStop() =
        counter("60-counter", AppPrefs().startCounter(daysAgo(106)).reversal(daysAgo(19)))

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun counterNextStopArabic() = counter("61-counter-ar", AppPrefs().startCounter(daysAgo(106)).reversal(daysAgo(19)))

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun counterAfterASetbackArabic() = counter("62-counter-setback-ar", AppPrefs().startCounter(daysAgo(64)).relapse(daysAgo(4)))

    @Test fun counterStartsToday() = counter("63-counter-first", AppPrefs().startCounter(now))

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun setupArabic() = shot("08-setup-ar") {
        SetupScreen(ProtectionUi(setup = SetupFlow.initial().copy(mode = Mode.Guardian)), onEvent = {})
    }

    @Composable
    private fun Pin() =
        PinPromptScreen(ProtectionUi(pinEntry = "123"), onDigit = {}, onDelete = {}, onSubmit = {}, onForgot = {}, onBack = {})

    @Test fun pin() = shot("09-pin") { Pin() }

    @Test fun ready() = shot("11-ready") {
        ReadyPage(
            items = listOf(
                ReadyItem("Ruwano is your Home app", "Ruwano is not your Home app", ok = true, fix = {}),
                ReadyItem("Uninstall protection is on", "Uninstall protection is off", ok = false, fix = {}),
            ),
            onDone = {},
        )
    }

    /** The end of a trial's setup: the filter line, off. */
    private fun readyFilter(name: String) = shot(name) {
        val c = compose.activity
        ReadyPage(
            items = listOf(
                ReadyItem(c.getString(com.ruwano.launcher.R.string.ready_item_home), "", ok = true, fix = {}),
                ReadyItem(c.getString(com.ruwano.launcher.R.string.ready_item_uninstall), "", ok = true, fix = {}),
                ReadyItem(
                    "", c.getString(com.ruwano.launcher.R.string.ready_item_filter_off), ok = false, fix = {},
                    optional = true, fixLabel = com.ruwano.launcher.R.string.ready_open,
                ),
            ),
            onDone = {},
        )
    }

    @Test fun readyFilterOff() = readyFilter("80-ready-filter")

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun readyFilterOffArabic() = readyFilter("81-ready-filter-ar")

    @Composable
    private fun HomeWithLines(many: Boolean) = HomeScreen(
        nowMs = now,
        favorites = if (many) (favorites + favorites + favorites).take(8).mapIndexed { i, a -> a.copy(packageName = "p$i") } else favorites,
        onOpenApp = {}, onLongPressApp = {}, onOpenList = {}, onOpenSettings = {},
        showAllApps = true, onSupport = {},
    )

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun homeSupportArabic() = shot("82-home-support-ar") { HomeWithLines(many = false) }

    @Test fun homeSupportLarge() = shot("83-home-support-large") { Large { HomeWithLines(many = true) } }

    @Test fun setupTest() = shot("13-setup-test") {
        SetupScreen(ProtectionUi(setup = SetupFlow.initial().copy(mode = Mode.Test)), onEvent = {})
    }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun stepAway() = shot("10-step-away") {
        androidx.compose.foundation.layout.Column { StepAwayHeader(untilMs = now + 25 * 60_000L, nowMs = now, lineIndex = 0) }
    }

    private fun actions() = ProtectionActions(
        onSwitchToGuardian = {}, onChangePin = {}, onTurnOff = {}, onCancelTurnOff = {},
        onFinish = {}, onApproved = {}, onBack = {}, guard = UninstallGuard.Admin, onEnableGuard = {},
    )

    @Test fun setupRecapChild() = shot("20-setup-recap-child") {
        SetupScreen(ProtectionUi(setup = SetupFlow.initial().copy(step = SetupStep.Recap, mode = Mode.Guardian)), onEvent = {})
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

    /** Apps on the pretend phone, one of them a browser, and the cover set to women. Then a tap on each of [rows]. */
    private fun open(vararg rows: Int?): () -> Unit = {
        val context = compose.activity
        val pm = org.robolectric.Shadows.shadowOf(context.packageManager)
        listOf("Chrome", "Instagram", "TikTok", "WhatsApp", "YouTube", "Shop", "Bank", "Notes", "Settings").forEach { app ->
            val activity = android.content.ComponentName("com.example." + app.lowercase(), "Main")
            pm.addActivityIfNotPresent(activity).nonLocalizedLabel = app
            pm.addIntentFilterForActivity(
                activity,
                android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER) },
            )
        }
        describe(pm)
        com.ruwano.launcher.data.AppCatalog.refresh(context)
        com.ruwano.launcher.data.screen.CoverSettingsStore.update(context) {
            it.copy(gender = com.ruwano.launcher.core.CoverGender.Women, apps = setOf("com.example.chrome", "com.example.tiktok"))
        }
        val until = System.nanoTime() + 5_000_000_000L
        while (com.ruwano.launcher.data.AppCatalog.apps.value.size < 9 && System.nanoTime() < until) Thread.sleep(50)
        compose.waitForIdle()
        fun settle() = repeat(5) {
            Thread.sleep(100)
            compose.waitForIdle()
        }
        settle()
        rows.filterNotNull().forEach { row ->
            compose.onNodeWithText(context.getString(row)).performScrollTo().performClick()
            settle()
        }
    }

    /** What the installed apps declare: a browser, social apps, a shop with a web screen, one without internet, the phone's settings. */
    private fun describe(pm: org.robolectric.shadows.ShadowPackageManager) {
        fun info(app: String) = pm.getInternalMutablePackageInfo("com.example.$app")
        listOf("chrome", "instagram", "tiktok", "whatsapp", "youtube", "shop", "bank", "settings").forEach {
            info(it).requestedPermissions = arrayOf(android.Manifest.permission.INTERNET)
        }
        listOf("instagram", "tiktok", "whatsapp", "youtube").forEach {
            info(it).applicationInfo!!.category = android.content.pm.ApplicationInfo.CATEGORY_SOCIAL
        }
        pm.addActivityIfNotPresent(android.content.ComponentName("com.example.shop", "ShopWebViewActivity"))
        info("settings").applicationInfo!!.flags =
            android.content.pm.ApplicationInfo.FLAG_INSTALLED or android.content.pm.ApplicationInfo.FLAG_SYSTEM
        pm.addIntentFilterForActivity(
            android.content.ComponentName("com.example.settings", "Main"),
            android.content.IntentFilter(android.provider.Settings.ACTION_SETTINGS).apply { addCategory(android.content.Intent.CATEGORY_DEFAULT) },
        )
        pm.addIntentFilterForActivity(
            android.content.ComponentName("com.example.chrome", "Main"),
            android.content.IntentFilter(android.content.Intent.ACTION_VIEW).apply {
                addCategory(android.content.Intent.CATEGORY_DEFAULT)
                addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                addDataScheme("https")
            },
        )
    }

    /** The Protection page whole, on a very tall screen, after a tap on each of [rows]: the page they open is the picture then. */
    private fun protectionLong(name: String, vararg rows: Int?, mode: Mode = Mode.Test) = shot(name, act = open(*rows)) {
        ProtectionScreen(ProtectionUi(mode = mode, guardOn = true), actions())
    }

    /** Each page behind a row of Protection, in Arabic. */
    private fun part(name: String, row: Int, mode: Mode = Mode.Test) = protectionLong(name, row, mode = mode)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun partFilter() = part("91-part-filter-ar", com.ruwano.launcher.R.string.dns_filter_title)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun partClosed() = part("92-part-closed-ar", com.ruwano.launcher.R.string.closed_group)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun partStrong() = part("93-part-strong-ar", com.ruwano.launcher.R.string.strong_title)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun partBedtime() = part("94-part-bedtime-ar", com.ruwano.launcher.R.string.bedtime_title)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun partNote() = part("95-part-note-ar", com.ruwano.launcher.R.string.note_section)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun partChecks() = part("96-part-checks-ar", com.ruwano.launcher.R.string.status_title)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun partMode() = part("97-part-mode-ar", com.ruwano.launcher.R.string.mode_row_test)

    @Test fun partModeGuardian() = part("98-part-mode-guardian", com.ruwano.launcher.R.string.mode_row_guardian, Mode.Guardian)

    @Config(qualifiers = LONG)
    @Test
    fun protectionWhole() = protectionLong("31-protection-whole", null)

    @Config(qualifiers = LONG)
    @Test
    fun coverOptions() = protectionLong("33-cover-page", com.ruwano.launcher.R.string.cover_title)

    @Test fun coverApps() = protectionLong("34-cover-apps", com.ruwano.launcher.R.string.cover_title, com.ruwano.launcher.R.string.cover_apps_title)

    @Test fun filterApps() = protectionLong("35-filter-apps", com.ruwano.launcher.R.string.dns_filter_title, com.ruwano.launcher.R.string.filter_apps_title)

    @Test
    fun linksClosedMore() =
        protectionLong(
            "40-links-closed-more",
            com.ruwano.launcher.R.string.closed_group,
            com.ruwano.launcher.R.string.links_closed_title,
            com.ruwano.launcher.R.string.pick_more,
        )

    @Test fun linksClosed() = protectionLong("36-links-closed", com.ruwano.launcher.R.string.closed_group, com.ruwano.launcher.R.string.links_closed_title)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun filterAppsArabic() = protectionLong("37-filter-apps-ar", com.ruwano.launcher.R.string.dns_filter_title, com.ruwano.launcher.R.string.filter_apps_title)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun linksClosedArabic() = protectionLong("38-links-closed-ar", com.ruwano.launcher.R.string.closed_group, com.ruwano.launcher.R.string.links_closed_title)

    @Test fun coverHelper() = protectionLong("39-cover-helper", com.ruwano.launcher.R.string.cover_title, com.ruwano.launcher.R.string.cover_scroll_turn_on)

    @Config(qualifiers = "ar-$LONG")
    @Test
    fun protectionWholeArabic() = protectionLong("32-protection-whole-ar", null)

    @Config(qualifiers = "ar-$LONG")
    @Test
    fun coverPageArabic() = protectionLong("33-cover-page-ar", com.ruwano.launcher.R.string.cover_title)

    /** Android's largest text. */
    @Composable
    private fun Large(content: @Composable () -> Unit) {
        val d = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 2f),
            content = content,
        )
    }

    private fun protectionLarge(name: String, row: Int?) = shot(name, act = open(row)) {
        Large { ProtectionScreen(ProtectionUi(mode = Mode.Test, guardOn = true), actions()) }
    }

    @Config(qualifiers = "ar-$LONG")
    @Test
    fun protectionLargeText() = protectionLarge("70-protection-large-ar", null)

    @Config(qualifiers = LONG)
    @Test
    fun coverLargeText() = protectionLarge("71-cover-large", com.ruwano.launcher.R.string.cover_title)

    /** The "not available" page with a Guardian and the person's own note. */
    private fun closed(name: String, large: Boolean) {
        val c = compose.activity
        com.ruwano.launcher.data.NoteStore.save(c, if (name.endsWith("-ar")) "من أجل أهلي ونفسي." else "For my family, and for myself.", byGuardian = false)
        shot(name) {
            val page = @Composable {
                com.ruwano.launcher.ui.UnavailablePage(
                    packageName = null,
                    title = c.getString(com.ruwano.launcher.R.string.blocked_app_title, "Reddit"),
                    body = c.getString(com.ruwano.launcher.R.string.blocked_app_body_guardian),
                    primaryLabel = c.getString(com.ruwano.launcher.R.string.overlay_home),
                    onPrimary = {},
                    pinned = {
                        com.ruwano.launcher.ui.TonalButton(c.getString(com.ruwano.launcher.R.string.settings_support), {})
                        androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
                    },
                    onGuardian = {},
                )
            }
            if (large) Large(page) else page()
        }
        com.ruwano.launcher.data.NoteStore.save(c, "", byGuardian = false)
    }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun closedArabic() = closed("72-closed-note-ar", large = false)

    @Test fun closedLargeText() = closed("73-closed-note-large", large = true)

    /** The app list with a search that finds only an app the "adult content" switch keeps closed. */
    private fun searchClosed(name: String) = shot(
        name,
        act = {
            compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("tele")
            compose.waitForIdle()
        },
    ) {
        com.ruwano.launcher.AppListScreen(
            apps = favorites, recent = emptyList(), loading = false, loadError = null, mode = Mode.Guardian,
            onOpenApp = {}, onLongPressApp = {}, onSettings = {}, onOpenProtection = {},
            closedApps = listOf(AppInfo("Telegram", "org.telegram.messenger")),
        )
    }

    @Test fun searchForAClosedApp() = searchClosed("41-search-closed")

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun searchForAClosedAppArabic() = searchClosed("42-search-closed-ar")

    /** The one search field on the pages of Protection, with [words] typed. */
    private fun searchOn(name: String, words: String, vararg rows: Int?) = shot(
        name,
        act = {
            open(*rows)()
            compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput(words)
            compose.waitForIdle()
        },
    ) {
        ProtectionScreen(ProtectionUi(mode = Mode.Test, guardOn = true), actions())
    }

    @Test fun searchOnFilterApps() =
        searchOn("99-search-filter-apps", "You", com.ruwano.launcher.R.string.dns_filter_title, com.ruwano.launcher.R.string.filter_apps_title)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun searchOnFilterAppsArabic() =
        searchOn("100-search-filter-apps-ar", "zz", com.ruwano.launcher.R.string.dns_filter_title, com.ruwano.launcher.R.string.filter_apps_title)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun searchOnCoverAppsArabic() =
        searchOn("101-search-cover-apps-ar", "You", com.ruwano.launcher.R.string.cover_title, com.ruwano.launcher.R.string.cover_apps_title)

    /** The approved list opened on one app from its closed page, with an app whose sites the filter closes. */
    @Test fun approvedOnOneApp() = shot("43-approved-find") {
        com.ruwano.launcher.ui.launcher.ApprovedAppsPage(
            apps = favorites + AppInfo("Pinterest", "com.pinterest"),
            prefs = AppPrefs(dnsEnabled = true, allowed = setOf("com.pinterest")),
            onToggle = { _, _ -> }, onSetAll = { _, _ -> }, onResume = {}, onBack = {},
            find = "Pinterest",
        )
    }

    /** The approved list as the guardian finds it: some approved, one of them limited, one new, the rest. */
    private fun approved(name: String, large: Boolean = false) = shot(name) {
        val pinterest = AppInfo("Pinterest", "com.pinterest")
        val spotify = AppInfo("Spotify", "com.spotify.music")
        val all = favorites + pinterest + spotify + AppInfo("Zoom", "us.zoom.videomeetings")
        val page = @Composable {
            com.ruwano.launcher.ui.launcher.ApprovedAppsPage(
                apps = all,
                prefs = AppPrefs(
                    dnsEnabled = true,
                    allowed = setOf(favorites[0].packageName, pinterest.packageName),
                    seen = all.map { it.packageName }.toSet() - spotify.packageName,
                ),
                onToggle = { _, _ -> }, onSetAll = { _, _ -> }, onResume = {}, onBack = {},
                roles = setOf(favorites[1].packageName),
            )
        }
        if (large) Large(page) else page()
    }

    @Test fun approvedList() = approved("102-approved")

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun approvedListArabic() = approved("103-approved-ar")

    @Test fun approvedListLarge() = approved("105-approved-large", large = true)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun approvedListLargeArabic() = approved("106-approved-large-ar", large = true)

    @Test fun approvedListFailed() = shot("104-approved-failed") {
        com.ruwano.launcher.ui.launcher.ApprovedAppsPage(
            apps = emptyList(), prefs = AppPrefs(),
            onToggle = { _, _ -> }, onSetAll = { _, _ -> }, onResume = {}, onBack = {},
            loadError = IllegalStateException(),
        )
    }

    @Test fun limitWithoutUsageAccess() = shot("44-limit") {
        com.ruwano.launcher.ui.launcher.LimitDialog("YouTube", null, onPick = {}, onDismiss = {}, onProtection = {})
    }

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun limitWithoutUsageAccessArabic() = shot("45-limit-ar") {
        com.ruwano.launcher.ui.launcher.LimitDialog("YouTube", null, onPick = {}, onDismiss = {}, onProtection = {})
    }

    private fun breakQuestion(name: String) = shot(
        name,
        act = {
            val half = compose.activity.resources.getQuantityString(com.ruwano.launcher.R.plurals.away_minutes, 30, 30)
            compose.onNodeWithContentDescription(half).performScrollTo().performClick()
            compose.waitForIdle()
        },
    ) {
        SupportPage(
            prefs = AppPrefs(), nowMs = now, onStepAway = {}, onStartCounter = {}, onBack = {},
            breakEndsEarly = true, onProtection = {},
        )
    }

    @Test fun breakAsked() = breakQuestion("46-break")

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun breakAskedArabic() = breakQuestion("47-break-ar")

    private fun gate(name: String, bypassed: Boolean) = shot(name) {
        com.ruwano.launcher.ui.launcher.GateClosedDialog(bypassed = bypassed, onTurnOn = {}, onProtection = {}, onDismiss = {})
    }

    @Test fun gateFilterOff() = gate("48-gate-off", bypassed = false)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun gatePrivateDnsArabic() = gate("49-gate-dns-ar", bypassed = true)

    private fun help(name: String, question: Int) = shot(
        name,
        act = {
            compose.onNodeWithText(compose.activity.getString(question)).performClick()
            compose.waitForIdle()
        },
    ) { com.ruwano.launcher.ui.launcher.HelpPage(onBack = {}) }

    @Test fun helpUrge() = help("50-help", com.ruwano.launcher.R.string.help_q2)

    @Config(qualifiers = "ar-$PHONE")
    @Test
    fun helpUrgeArabic() = help("51-help-ar", com.ruwano.launcher.R.string.help_q2)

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
                        .background(com.ruwano.launcher.ui.RuwanoSurfaceRaised)
                        .padding(24.dp),
                ) {
                    androidx.compose.material3.Text(
                        if (danger) "Turn off protection?" else "Start a 30-minute break?",
                        style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                        color = com.ruwano.launcher.ui.RuwanoTextPrimary,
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
        compose.mainClock.autoAdvance = false
        shot(name, act = { compose.mainClock.advanceTimeBy(500) }) {
            val page = @Composable { com.ruwano.launcher.ui.BreathingDialog({}) }
            if (large) Large(page) else page()
        }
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
}

private const val PHONE = "w411dp-h891dp-xxhdpi"
private const val LONG = "w411dp-h4600dp-hdpi"
