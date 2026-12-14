package com.ruwano.launcher.data

import android.app.Application
import android.content.Context
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.core.AppPrefsCodec
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What a start does with the saved app choices: read them, or, when they are lost, keep the filter as it was. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppPrefsStoreTest {
    private lateinit var app: Application

    private fun file(name: String) = app.getSharedPreferences(name, Context.MODE_PRIVATE)

    private fun filterWasOn(on: Boolean) = file("ruwano_vpn").edit().putBoolean("wanted", on).commit()

    @Before fun start() {
        app = RuntimeEnvironment.getApplication()
        AppPrefsStore.forgetForTest()
    }

    @After fun end() = AppPrefsStore.forgetForTest()

    @Test fun aNewInstallStartsWithTheFilterOffAndNoWarning() {
        AppPrefsStore.init(app)
        assertFalse(AppPrefsStore.lostAtStart)
        assertFalse(AppPrefsStore.prefs.value.dnsEnabled)
    }

    @Test fun aSaveThatReadsIsKept() {
        val saved = AppPrefs(dnsEnabled = true, hidden = setOf("com.game"))
        file("ruwano_apps").edit().putString("prefs", AppPrefsCodec.encode(saved)).commit()
        AppPrefsStore.init(app)
        assertFalse(AppPrefsStore.lostAtStart)
        assertTrue(AppPrefsStore.prefs.value.dnsEnabled)
        assertEquals(setOf("com.game"), AppPrefsStore.prefs.value.hidden)
    }

    @Test fun anUnreadableSaveKeepsTheFilterOnAndAnOldCopy() {
        filterWasOn(true)
        file("ruwano_apps").edit().putInt("prefs", 7).commit()
        AppPrefsStore.init(app)
        assertTrue(AppPrefsStore.lostAtStart)
        assertTrue(AppPrefsStore.prefs.value.dnsEnabled)
        assertEquals("7", file("ruwano_apps").getString("prefs_unreadable", null))
        // The new start is saved at once, so the next start reads it.
        assertNotNull(file("ruwano_apps").getString("prefs", null))
    }

    @Test fun aSaveThatVanishedKeepsTheFilterAsItWas() {
        filterWasOn(true)
        file("ruwano_apps_saved").edit().putBoolean("saved", true).commit()
        AppPrefsStore.init(app)
        assertTrue(AppPrefsStore.lostAtStart)
        assertTrue(AppPrefsStore.prefs.value.dnsEnabled)
    }

    @Test fun aFilterThatWasTurnedOffStaysOff() {
        filterWasOn(false)
        file("ruwano_apps_saved").edit().putBoolean("saved", true).commit()
        AppPrefsStore.init(app)
        assertTrue(AppPrefsStore.lostAtStart)
        assertFalse(AppPrefsStore.prefs.value.dnsEnabled)
    }

    @Test fun theLossIsCountedOnce() {
        filterWasOn(true)
        file("ruwano_apps").edit().putInt("prefs", 7).commit()
        AppPrefsStore.init(app)
        assertTrue(AppPrefsStore.lostAtStart)
        AppPrefsStore.forgetForTest()
        AppPrefsStore.init(app)
        assertFalse(AppPrefsStore.lostAtStart)
        assertTrue(AppPrefsStore.prefs.value.dnsEnabled)
    }

    @Test fun aChoiceMadeAfterwardsMarksTheSave() {
        AppPrefsStore.init(app)
        AppPrefsStore.update { it.copy(hidden = setOf("com.game")) }
        assertTrue(file("ruwano_apps_saved").getBoolean("saved", false))
    }
}
