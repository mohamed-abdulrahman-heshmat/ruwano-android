package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrongLayerPolicyTest {
    private val apps = mapOf(
        "game" to AppInfo("Game", "game"),
        "school" to AppInfo("School", "school"),
        "phone" to AppInfo("Phone", "phone", essential = true),
    )
    private val own = "com.ruwano.launcher"

    private fun check(pkg: String?, prefs: AppPrefs, mode: Mode, gate: Boolean = true, now: Long = 0, unlisted: Boolean = false) =
        ForegroundPolicy.check(pkg, own, apps, prefs, mode, gate, now, unlistedUserApp = unlisted)

    @Test fun anUnlistedUserAppIsNotAvailableOnlyForTheGuardian() {
        assertEquals(ForegroundVerdict.NotAvailable, check("sideloaded", AppPrefs(), Mode.Guardian, unlisted = true))
        assertEquals(ForegroundVerdict.Ignore, check("sideloaded", AppPrefs(), Mode.SelfLock, unlisted = true))
        assertEquals(ForegroundVerdict.Ignore, check("keyboard", AppPrefs(), Mode.Guardian))
    }

    @Test fun aBreakAndBedtimeHoldAnAppWithNoIconInEveryMode() {
        val away = AppPrefs().startStepAway(15, 0)
        assertEquals(ForegroundVerdict.Paused, check("sideloaded", away, Mode.SelfLock, now = 5, unlisted = true))
        val night = ForegroundPolicy.check("sideloaded", own, apps, AppPrefs(), Mode.SelfLock, true, 0, unlistedUserApp = true, bedtimeNow = true)
        assertEquals(ForegroundVerdict.Paused, night)
        // A keyboard or a part of the phone (not an unlisted app the person installed) is still left alone.
        assertEquals(ForegroundVerdict.Ignore, check("keyboard", away, Mode.SelfLock, now = 5))
    }

    @Test fun theHomeAndDefaultAppPickersOfThePermissionControllerAreHomeSettings() {
        val pc = "com.google.android.permissioncontroller"
        assertTrue(SettingsGuard.isHomeSettings(pc, "com.android.permissioncontroller.role.ui.HomeSettingsActivity"))
        assertTrue(SettingsGuard.isHomeSettings(pc, "com.android.permissioncontroller.role.ui.DefaultAppActivity"))
        assertTrue(SettingsGuard.isHomeSettings(pc, "com.android.permissioncontroller.role.ui.RequestRoleActivity"))
        assertFalse(SettingsGuard.isHomeSettings(pc, "com.android.permissioncontroller.permission.ui.GrantPermissionsActivity"))
    }

    @Test fun stepAwayPausesEveryAppEvenTheEssentialOnes() {
        val away = AppPrefs().startStepAway(15, 0)
        assertEquals(ForegroundVerdict.Paused, check("phone", away, Mode.SelfLock, now = 5))
        assertEquals(ForegroundVerdict.Paused, check("school", away.setAllowed("school", true), Mode.Guardian, now = 5))
        assertEquals(ForegroundVerdict.Paused, check("game", away, Mode.SelfLock, now = 5))
        assertEquals(ForegroundVerdict.Ignore, check("game", away, Mode.SelfLock, now = 15 * 60_000L + 1))
    }

    @Test fun theAccessibilityScreenOpensDuringTheGuardiansWindowOnly() {
        val screen = "com.android.settings.accessibility.AccessibilitySettings"
        assertTrue(SettingsGuard.shouldBlock("com.android.settings", screen, true))
        org.junit.Assert.assertFalse(SettingsGuard.shouldBlock("com.android.settings", screen, true, allowAccessibility = true))
        // The window opens that one screen only.
        assertTrue(SettingsGuard.shouldBlock("com.android.settings", "com.android.settings.vpn2.VpnSettings", true, allowAccessibility = true))
        assertTrue(SettingsGuard.shouldBlock("com.android.settings", "com.android.settings.DeviceAdminSettings", true, allowAccessibility = true))
    }

    @Test fun ignoresOwnSystemAndUnknownPackages() {
        assertEquals(ForegroundVerdict.Ignore, check(own, AppPrefs(), Mode.Guardian))
        assertEquals(ForegroundVerdict.Ignore, check("com.android.systemui", AppPrefs(), Mode.Guardian))
        assertEquals(ForegroundVerdict.Ignore, check(null, AppPrefs(), Mode.Guardian))
    }

    @Test fun theGuardIgnoresNonLaunchableSystemPackages() {
        // Window changes reach the guard from keyboards and system UI too: only launchable apps are gated.
        assertEquals(ForegroundVerdict.Ignore, check("com.android.systemui", AppPrefs(), Mode.Guardian))
        assertEquals(ForegroundVerdict.Ignore, check("com.google.android.inputmethod.latin", AppPrefs(), Mode.Guardian))
        assertEquals(ForegroundVerdict.NotAvailable, check("game", AppPrefs(), Mode.Guardian))
    }

    @Test fun aSystemInterfaceOverlayIsNotAnAppBeingOpened() {
        // Face unlock's window on the lock screen and over apps: the system interface, not one of its screens.
        assertFalse(ForegroundPolicy.judgesWindow(systemUi = true, isActivity = false))
        // Its own screens (the face settings page behind its launcher icon) are still judged.
        assertTrue(ForegroundPolicy.judgesWindow(systemUi = true, isActivity = true))
        // Unknown class: judged as before.
        assertTrue(ForegroundPolicy.judgesWindow(systemUi = true, isActivity = null))
        // Any other app (installed, or a preinstalled browser) is always judged, overlay or not.
        assertTrue(ForegroundPolicy.judgesWindow(systemUi = false, isActivity = false))
    }

    @Test fun theScreenLockCheckPassesButNotTheRestOfSettings() {
        // Opened by the Journal lock on Android 9 and 10.
        assertTrue(SystemPass.isLockCheck("com.android.settings", "com.android.settings.password.ConfirmDeviceCredentialActivity"))
        assertTrue(SystemPass.isLockCheck("com.android.settings", "com.android.settings.password.ConfirmLockPassword\$InternalActivity"))
        assertTrue(SystemPass.isLockCheck("com.android.settings", "com.android.settings.password.ConfirmLockPattern"))
        // Choosing a new lock, and Settings itself, are not a check.
        assertFalse(SystemPass.isLockCheck("com.android.settings", "com.android.settings.password.ChooseLockGeneric"))
        assertFalse(SystemPass.isLockCheck("com.android.settings", "com.android.settings.Settings"))
        // Only in Settings: an app's own screen with the same name is judged like the app.
        assertFalse(SystemPass.isLockCheck("com.example.game", "com.example.game.ConfirmLockActivity"))
        assertFalse(SystemPass.isLockCheck("com.android.settings", null))
    }

    @Test fun guardianCoversUnapprovedAppsAndClosedGate() {
        assertEquals(ForegroundVerdict.NotAvailable, check("game", AppPrefs(), Mode.Guardian))
        val approved = AppPrefs().setAllowed("school", true)
        assertEquals(ForegroundVerdict.Ignore, check("school", approved, Mode.Guardian))
        assertEquals(ForegroundVerdict.NotAvailable, check("school", approved, Mode.Guardian, gate = false))
    }

    @Test fun phoneCameraAndSettingsAreCoveredLikeAnyApp() {
        assertEquals(ForegroundVerdict.NotAvailable, check("phone", AppPrefs(), Mode.Guardian))
        assertEquals(ForegroundVerdict.Ignore, check("phone", AppPrefs().setAllowed("phone", true), Mode.Guardian, gate = false))
        assertEquals(ForegroundVerdict.Paused, check("phone", AppPrefs().pause("phone", 1_000, 0), Mode.SelfLock, now = 5))
        assertEquals(ForegroundVerdict.NotAvailable, check("phone", AppPrefs().hide("phone"), Mode.SelfLock))
    }

    @Test fun aCallAndRuwanosOwnSettingsStepsAreNeverCovered() {
        assertTrue(SystemPass.covers("phone", essential = true, callActive = true, settingsOpened = false, callApp = true))
        // A call lets the phone app through, not Settings or Camera.
        assertFalse(SystemPass.covers("camera", essential = true, callActive = true, settingsOpened = false, callApp = false))
        assertFalse(SystemPass.covers("phone", essential = true, callActive = false, settingsOpened = true, callApp = false))
        assertTrue(SystemPass.covers("com.android.settings", essential = true, callActive = false, settingsOpened = true, callApp = false))
        assertTrue(SystemPass.covers("com.google.android.permissioncontroller", essential = true, callActive = false, settingsOpened = true, callApp = false))
        // Not for an app that is not one of the three, and not with no call and no step.
        assertFalse(SystemPass.covers("game", essential = false, callActive = true, settingsOpened = true, callApp = false))
        assertFalse(SystemPass.covers("com.android.settings", essential = true, callActive = false, settingsOpened = false, callApp = true))
    }

    @Test fun pausedAppsAreCoveredInBothModes() {
        val prefs = AppPrefs().setAllowed("game", true).pause("game", 10_000, 0)
        assertEquals(ForegroundVerdict.Paused, check("game", prefs, Mode.Guardian, now = 5))
        assertEquals(ForegroundVerdict.Paused, check("game", prefs, Mode.SelfLock, now = 5))
        assertEquals(ForegroundVerdict.Ignore, check("game", prefs, Mode.SelfLock, now = 20_000))
    }

    @Test fun hiddenAppsAreCoveredInBothModes() {
        assertEquals(ForegroundVerdict.NotAvailable, check("game", AppPrefs().hide("game"), Mode.SelfLock))
    }

    @Test fun anApprovedAppHiddenInSelfLockOpensInGuardianMode() {
        val prefs = AppPrefs().hide("game").setAllowed("game", true)
        assertEquals(ForegroundVerdict.Ignore, check("game", prefs, Mode.Guardian))
        assertEquals(ForegroundVerdict.NotAvailable, check("game", AppPrefs().hide("game"), Mode.Guardian))
    }

    @Test fun settingsGuardBlocksPermissionScreensByClassName() {
        val s = "com.android.settings"
        assertTrue(SettingsGuard.shouldBlock(s, "com.android.settings.DeviceAdminSettings", true))
        assertTrue(SettingsGuard.shouldBlock(s, "com.android.settings.accessibility.AccessibilitySettings", true))
        assertTrue(SettingsGuard.shouldBlock("com.samsung.android.settings", "x.vpn2.VpnSettings", true))
        assertTrue(SettingsGuard.shouldBlock(s, "com.android.settings.Settings\$PrivateDnsSettingsActivity", true))
    }

    @Test fun settingsGuardNeverTouchesUninstallOrOtherApps() {
        assertFalse(SettingsGuard.shouldBlock("com.google.android.packageinstaller", "UninstallerActivity", true))
        assertFalse(SettingsGuard.shouldBlock("com.android.settings", "com.android.settings.applications.InstalledAppDetails", true))
        // Not an admin yet: Ruwano opens this screen to add itself (closed while the admin is on: see below).
        assertFalse(SettingsGuard.shouldBlock("com.android.settings", "com.android.settings.DeviceAdminAdd", true, adminActive = false))
        assertFalse(SettingsGuard.shouldBlock("com.some.app", "com.some.app.VpnSettings", true))
    }

    /** The add screen is also where an active admin is turned off: closed only while Ruwano is an admin. */
    @Test fun deviceAdminAddClosesOnlyWhileTheAdminIsOn() {
        val s = "com.android.settings"
        val screens = listOf(
            "com.android.settings.DeviceAdminAdd", // Android 9
            "com.android.settings.applications.specialaccess.deviceadmin.DeviceAdminAdd", // Android 10 and later
        )
        for (c in screens) {
            assertTrue(c, SettingsGuard.shouldBlock(s, c, guardian = true, adminActive = true))
            // Not an admin yet: Ruwano opens this screen itself to add the admin.
            assertFalse(c, SettingsGuard.shouldBlock(s, c, guardian = true, adminActive = false))
            // Self-lock stays open.
            assertFalse(c, SettingsGuard.shouldBlock(s, c, guardian = false, adminActive = true))
        }
        assertFalse(SettingsGuard.isDeviceAdminAdd("com.android.settings.DeviceAdminSettings"))
        assertFalse(SettingsGuard.isDeviceAdminAdd(null))
    }

    /** Private DNS stays closed in child mode, except while it already sends lookups around the filter. */
    @Test fun privateDnsOpensOnlyToUndoABypass() {
        val s = "com.android.settings"
        val c = "com.android.settings.Settings\$PrivateDnsSettingsActivity"
        assertTrue(SettingsGuard.shouldBlock(s, c, guardian = true))
        assertFalse(SettingsGuard.shouldBlock(s, c, guardian = true, lookupsBypass = true))
        // Only that screen: the rest stays closed.
        assertTrue(SettingsGuard.shouldBlock(s, "com.android.settings.vpn2.VpnSettings", guardian = true, lookupsBypass = true))
    }

    @Test fun settingsGuardIgnoresAnUnknownScreen() {
        val s = "com.android.settings"
        val c = "com.android.settings.DeviceAdminSettings"
        assertFalse(SettingsGuard.shouldBlock(null, c, true))
        assertFalse(SettingsGuard.shouldBlock(s, null, true))
    }

    /** Play's Accessibility API policy: without a parent or guardian, no Android settings screen is covered. */
    @Test fun selfLockNeverCoversAnAndroidSettingsScreen() {
        val s = "com.android.settings"
        val screens = listOf(
            s to "com.android.settings.DeviceAdminSettings",
            s to "com.android.settings.accessibility.AccessibilitySettings",
            s to "com.android.settings.vpn2.VpnSettings",
            s to "com.android.settings.Settings\$PrivateDnsSettingsActivity",
            s to "com.android.settings.Settings\$DevelopmentSettingsDashboardActivity",
            s to "com.android.settings.Settings\$UsageAccessSettingsActivity",
            "com.android.vpndialogs" to "com.android.vpndialogs.ManageDialog",
        )
        for ((pkg, cls) in screens) {
            assertTrue(cls, SettingsGuard.shouldBlock(pkg, cls, guardian = true))
            assertFalse(cls, SettingsGuard.shouldBlock(pkg, cls, guardian = false))
        }
        val home = "com.android.settings.Settings\$HomeSettingsActivity"
        assertTrue(SettingsGuard.shouldBlockHomePicker(s, home, guardian = true, ruwanoIsHome = true))
        assertFalse(SettingsGuard.shouldBlockHomePicker(s, home, guardian = false, ruwanoIsHome = true))
        assertFalse(SettingsGuard.shouldBlockInstall("com.google.android.packageinstaller", "x.PackageInstallerActivity", false))
    }

    @Test fun homePickerStaysOpenWhenItIsNeeded() {
        val s = "com.android.settings"
        val home = "com.android.settings.Settings\$HomeSettingsActivity"
        assertFalse(SettingsGuard.shouldBlockHomePicker(s, home, guardian = true, ruwanoIsHome = false))
        assertFalse(SettingsGuard.shouldBlockHomePicker(s, "com.android.settings.Settings", true, true))
    }
}

/** User test 2: the guard's own blind spots and the guardian's short windows. */
class UserTest2GuardTest {
    private val settings = "com.android.settings"
    private val installer = "com.google.android.packageinstaller"

    @Test fun usageAccessOpensOnlyForTheGuardiansWindow() {
        val cls = "com.android.settings.Settings\$UsageAccessSettingsActivity"
        assertTrue(SettingsGuard.shouldBlock(settings, cls, guardian = true))
        assertFalse(SettingsGuard.shouldBlock(settings, cls, true, allowUsageAccess = true))
        // The window is for usage access only: every other guarded screen stays closed.
        assertTrue(SettingsGuard.shouldBlock(settings, "com.android.settings.DeviceAdminSettings", true, allowUsageAccess = true))
        assertTrue(SettingsGuard.shouldBlock(settings, "x.VpnSettings", true, allowUsageAccess = true))
    }

    @Test fun displayOverOtherAppsIsCoveredExceptInTheGuardiansWindow() {
        // The list (Android 11 and later) and one app's page (Android 10 and earlier).
        val screens = listOf(
            "com.android.settings.Settings\$OverlaySettingsActivity",
            "com.android.settings.Settings\$AppDrawOverlaySettingsActivity",
        )
        for (cls in screens) {
            assertTrue(cls, SettingsGuard.shouldBlock(settings, cls, guardian = true))
            assertFalse(cls, SettingsGuard.shouldBlock(settings, cls, true, allowOverlay = true))
            assertFalse(cls, SettingsGuard.shouldBlock(settings, cls, guardian = false))
        }
        // Found by its title inside the generic SubSettings page.
        val sub = "com.android.settings.SubSettings"
        assertTrue(SettingsGuard.shouldBlock(settings, sub, true, titlePage = GuardedPage.Overlay))
        assertFalse(SettingsGuard.shouldBlock(settings, sub, true, allowOverlay = true, titlePage = GuardedPage.Overlay))
        // Its window opens only this screen.
        assertTrue(SettingsGuard.shouldBlock(settings, "x.VpnSettings", true, allowOverlay = true))
        assertTrue(SettingsGuard.shouldBlock(settings, "com.android.settings.Settings\$UsageAccessSettingsActivity", true, allowOverlay = true))
    }

    @Test fun anOverlayPendingScreenCarriesItsOwnWindow() {
        assertEquals(GuardPass.Kind.Overlay, PendingScreen.Overlay.passKind)
        assertEquals(GuardPass.OVERLAY_MS, PendingScreen.Overlay.passMs)
    }

    @Test fun vpnDisconnectDialogIsClosedButConsentDialogIsNot() {
        val dialogs = "com.android.vpndialogs"
        assertTrue(SettingsGuard.shouldBlock(dialogs, "com.android.vpndialogs.ManageDialog", true))
        assertFalse(SettingsGuard.shouldBlock(dialogs, "com.android.vpndialogs.ConfirmDialog", true))
        assertFalse(SettingsGuard.shouldBlock(dialogs, "com.android.vpndialogs.ManageDialog", guardian = false))
    }

    @Test fun homeAppPickerIsRecognisedByClassName() {
        assertTrue(SettingsGuard.isHomeSettings(settings, "com.android.settings.Settings\$HomeSettingsActivity"))
        assertFalse(SettingsGuard.isHomeSettings(settings, "com.android.settings.Settings"))
        assertFalse(SettingsGuard.isHomeSettings("com.some.app", "com.some.app.HomeSettings"))
        assertFalse(SettingsGuard.isHomeSettings(null, null))
    }

    @Test fun everyInstallScreenIsCoveredWhateverItIsCalled() {
        for (cls in listOf("InstallInstalling", "InstallStaging", "InstallSuccess", "InstallFailed", "DeleteStagedFileOnResult")) {
            val covered = SettingsGuard.shouldBlockInstall(installer, "com.android.packageinstaller.$cls", true)
            assertEquals(cls, cls.startsWith("Install"), covered)
        }
    }

    @Test fun permissionPromptsInTheInstallerPackageStayOpen() {
        // On Android 9 the runtime-permission dialog lives in the installer package.
        val grant = "com.android.packageinstaller.permission.ui.GrantPermissionsActivity"
        assertFalse(SettingsGuard.shouldBlockInstall(installer, grant, true))
        assertFalse(SettingsGuard.shouldBlockInstall(installer, "com.android.packageinstaller.permission.ui.ManagePermissionsActivity", true))
    }

    @Test fun installWindowLetsTheGuardianInstall() {
        val cls = "com.android.packageinstaller.PackageInstallerActivity"
        assertTrue(SettingsGuard.shouldBlockInstall(installer, cls, guardian = true))
        assertFalse(SettingsGuard.shouldBlockInstall(installer, cls, true, installPass = true))
    }

    private val apps = mapOf(
        "launcher" to AppInfo("Other launcher", "launcher"),
        "settings" to AppInfo("Settings", "settings", essential = true),
        "game" to AppInfo("Game", "game"),
    )
    private val homes = setOf("launcher", "systemhome", "settings")

    private fun check(pkg: String, mode: Mode, prefs: AppPrefs = AppPrefs(), cls: String? = null) =
        ForegroundPolicy.check(pkg, "com.ruwano.launcher", apps, prefs, mode, true, 0, homes, cls)

    @Test fun anotherHomeAppIsCoveredInChildMode() {
        assertEquals(ForegroundVerdict.OtherHome, check("launcher", Mode.Guardian))
        // A home app with no launcher icon is covered too.
        assertEquals(ForegroundVerdict.OtherHome, check("systemhome", Mode.Guardian, cls = "com.android.launcher3.Launcher"))
    }

    @Test fun recentsScreenAndEssentialsAreNeverTreatedAsAnotherHome() {
        assertEquals(ForegroundVerdict.Ignore, check("systemhome", Mode.Guardian, cls = "com.android.quickstep.RecentsActivity"))
        // Settings is not "another home app" (it registers a fallback home screen); it is judged as an app, so approved it is open.
        assertEquals(ForegroundVerdict.Ignore, check("settings", Mode.Guardian, AppPrefs().setAllowed("settings", true)))
    }

    @Test fun selfLockAndApprovedLaunchersKeepTheOldRules() {
        assertEquals(ForegroundVerdict.Ignore, check("launcher", Mode.SelfLock))
        assertEquals(ForegroundVerdict.Ignore, check("launcher", Mode.Guardian, AppPrefs().setAllowed("launcher", true)))
        // Not a home app: the normal rule applies.
        assertEquals(ForegroundVerdict.NotAvailable, check("game", Mode.Guardian))
    }
}

class GuardPassTest {
    private var now = 1_000L
    private val pass = GuardPass { now }

    @Test fun aWindowEndsByItself() {
        assertFalse(pass.active(GuardPass.Kind.Install))
        pass.grant(GuardPass.Kind.Install, 10_000)
        assertTrue(pass.active(GuardPass.Kind.Install))
        assertEquals(10_000, pass.remainingMs(GuardPass.Kind.Install))
        now += 9_999
        assertTrue(pass.active(GuardPass.Kind.Install))
        now += 1
        assertFalse(pass.active(GuardPass.Kind.Install))
        assertEquals(0, pass.remainingMs(GuardPass.Kind.Install))
    }

    @Test fun windowsAreSeparateAndCanBeClosedEarly() {
        pass.grant(GuardPass.Kind.UsageAccess, 5_000)
        assertFalse(pass.active(GuardPass.Kind.Install))
        pass.revoke(GuardPass.Kind.UsageAccess)
        assertFalse(pass.active(GuardPass.Kind.UsageAccess))
        pass.grant(GuardPass.Kind.Install, 5_000)
        pass.grant(GuardPass.Kind.UsageAccess, 5_000)
        pass.revokeAll()
        assertFalse(pass.active(GuardPass.Kind.Install))
        assertFalse(pass.active(GuardPass.Kind.UsageAccess))
    }

    @Test fun aWindowIsNeverLongerThanTheCap() {
        pass.grant(GuardPass.Kind.Install, Long.MAX_VALUE)
        assertEquals(GuardPass.MAX_MS, pass.remainingMs(GuardPass.Kind.Install))
        pass.grant(GuardPass.Kind.Install, -5)
        assertFalse(pass.active(GuardPass.Kind.Install))
    }
}

class InstallGuardTest {
    @org.junit.Test
    fun blocksUnknownSourcesScreenOnlyInGuardianMode() {
        val cls = "com.android.settings.Settings\$ManageAppExternalSourcesActivity"
        org.junit.Assert.assertTrue(SettingsGuard.shouldBlockInstall("com.android.settings", cls, guardian = true))
        org.junit.Assert.assertFalse(SettingsGuard.shouldBlockInstall("com.android.settings", cls, guardian = false))
    }

    @org.junit.Test
    fun blocksInstallerButNeverUninstaller() {
        val pi = "com.google.android.packageinstaller"
        org.junit.Assert.assertTrue(SettingsGuard.shouldBlockInstall(pi, "com.android.packageinstaller.PackageInstallerActivity", true))
        org.junit.Assert.assertTrue(SettingsGuard.shouldBlockInstall(pi, "com.android.packageinstaller.InstallStart", true))
        org.junit.Assert.assertFalse(SettingsGuard.shouldBlockInstall(pi, "com.android.packageinstaller.UninstallerActivity", true))
        org.junit.Assert.assertFalse(SettingsGuard.shouldBlockInstall("com.whatsapp", "InstallStart", true))
        // Any uninstall screen stays reachable, even one whose name contains an install fragment.
        org.junit.Assert.assertFalse(SettingsGuard.shouldBlockInstall(pi, "com.android.packageinstaller.UninstallStart", true))
        // Android 14+ installer entry activity.
        org.junit.Assert.assertTrue(SettingsGuard.shouldBlockInstall(pi, "com.android.packageinstaller.v2.ui.InstallLaunch", true))
    }
}

class GateAndHealthTest {
    @org.junit.Test
    fun gateOpenWhenDnsNotWanted() {
        org.junit.Assert.assertTrue(Gate.healthy(dnsWanted = false, vpnRunning = false))
        org.junit.Assert.assertFalse(Gate.healthy(dnsWanted = true, vpnRunning = false))
        org.junit.Assert.assertTrue(Gate.healthy(dnsWanted = true, vpnRunning = true))
        org.junit.Assert.assertFalse(Gate.healthy(dnsWanted = true, vpnRunning = true, lookupsBypass = true))
        org.junit.Assert.assertTrue(Gate.healthy(dnsWanted = false, vpnRunning = false, lookupsBypass = true))
    }

    @org.junit.Test
    fun dnsOffIsNotAProblemButMissingGuardIsInGuardianMode() {
        val base = HealthInputs(
            Mode.Guardian, isDefaultHome = true, vpn = VpnState.NotConsented, resolverReachable = null,
            pinSet = true, dnsWanted = false, guardOn = false,
        )
        org.junit.Assert.assertEquals(ProtectionStatus.NeedsAttention(listOf(Reason.LockPartial)), ProtectionHealth.evaluate(base))
        org.junit.Assert.assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(base.copy(guardOn = true)))
        org.junit.Assert.assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(base.copy(mode = Mode.SelfLock)))
    }

    @org.junit.Test
    fun dnsDefaultsOffForNewInstallsButKeepsSavedValue() {
        org.junit.Assert.assertFalse(AppPrefs().dnsEnabled)
        org.junit.Assert.assertTrue(AppPrefsCodec.decode("dns=true").dnsEnabled)
        org.junit.Assert.assertFalse(AppPrefsCodec.decode("fav=").dnsEnabled)
        // A save from before the dns key existed keeps a filter that was already running.
        org.junit.Assert.assertTrue(AppPrefsCodec.decode("fav=", legacyDnsOn = true).dnsEnabled)
        org.junit.Assert.assertFalse(AppPrefsCodec.decode("dns=false", legacyDnsOn = true).dnsEnabled)
    }

    @Test fun aGenericSettingsPageIsToldApartByItsTitle() {
        val titles = mapOf("accessibility" to GuardedPage.Accessibility, "ruwano" to GuardedPage.Accessibility, "vpn" to GuardedPage.Vpn)
        val sub = "com.android.settings.SubSettings"
        // Reached from Settings search, or Ruwano's own on/off page: the class is SubSettings, the title says what it is.
        assertTrue(SettingsGuard.shouldBlock("com.android.settings", sub, true, titlePage = SettingsGuard.pageOf(" Accessibility ", titles)))
        assertTrue(SettingsGuard.shouldBlock("com.android.settings", sub, true, titlePage = SettingsGuard.pageOf("Ruwano", titles)))
        // The guardian's own step from Protection stays open.
        assertFalse(SettingsGuard.shouldBlock("com.android.settings", sub, true, allowAccessibility = true, titlePage = GuardedPage.Accessibility))
        // Any other page, and Self-lock, stay open.
        assertFalse(SettingsGuard.shouldBlock("com.android.settings", sub, true, titlePage = SettingsGuard.pageOf("Storage", titles)))
        assertFalse(SettingsGuard.shouldBlock("com.android.settings", sub, false, titlePage = GuardedPage.Vpn))
        assertFalse(SettingsGuard.shouldBlock("com.android.settings", sub, true, lookupsBypass = true, titlePage = GuardedPage.PrivateDns))
    }

    @Test fun usersAndAServicesOwnPageAreGuarded() {
        assertTrue(SettingsGuard.shouldBlock("com.android.settings", "com.android.settings.Settings\$UserSettingsActivity", true))
        assertTrue(SettingsGuard.shouldBlock("com.android.settings", "com.android.settings.Settings\$AccessibilityDetailsSettingsActivity", true))
        // The Settings home itself stays open.
        assertFalse(SettingsGuard.shouldBlock("com.android.settings", "com.android.settings.Settings", true))
    }

    @Test
    fun guardianModeCoversErasingThePhone() {
        for (screen in listOf(
            "com.android.settings.Settings\$FactoryResetActivity",
            "com.android.settings.MasterClearConfirm",
            "com.android.settings.Settings\$ResetDashboardActivity",
            "com.android.settings.ResetAppPrefDialog",
        )) {
            assertTrue(screen, SettingsGuard.shouldBlock("com.android.settings", screen, true))
            org.junit.Assert.assertFalse(screen, SettingsGuard.shouldBlock("com.android.settings", screen, false))
        }
    }
}
