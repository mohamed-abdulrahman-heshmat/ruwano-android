package com.ruwano.launcher.data

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import com.ruwano.launcher.core.AppFit
import com.ruwano.launcher.core.AppFit.Fit
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppTraits
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What is read from Android about apps of different countries and makers: by what they declare, not by a list of names. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34], application = Application::class)
class AppKindsTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val pm = shadowOf(context.packageManager)
    private val apps = mutableListOf<AppInfo>()

    private fun install(
        pkg: String,
        screens: List<String> = listOf("MainActivity"),
        internet: Boolean = true,
        system: Boolean = false,
        category: Int = ApplicationInfo.CATEGORY_UNDEFINED,
        answers: IntentFilter? = null,
    ) {
        screens.forEach { pm.addActivityIfNotPresent(ComponentName(pkg, "$pkg.$it")) }
        val info = pm.getInternalMutablePackageInfo(pkg)
        info.requestedPermissions = if (internet) arrayOf(android.Manifest.permission.INTERNET) else null
        info.applicationInfo!!.flags = ApplicationInfo.FLAG_INSTALLED or if (system) ApplicationInfo.FLAG_SYSTEM else 0
        info.applicationInfo!!.category = category
        if (answers != null) pm.addIntentFilterForActivity(ComponentName(pkg, "$pkg.${screens.first()}"), answers)
        apps += AppInfo(pkg.substringAfterLast('.'), pkg)
    }

    private fun filter(action: String, category: String = Intent.CATEGORY_DEFAULT) =
        IntentFilter(action).apply {
            addCategory(category)
            addCategory(Intent.CATEGORY_DEFAULT)
        }

    /** Filter, links, cover. */
    private fun fits(pkg: String): List<Fit> {
        val t: AppTraits = AppKinds.read(context, apps).getValue(pkg)
        return listOf(AppFit.filter(t), AppFit.links(t), AppFit.cover(t))
    }

    @Test fun anyBrowserIsKnownByWhatItOpens() {
        install(
            "tr.example.gezgin",
            answers = filter(Intent.ACTION_VIEW, Intent.CATEGORY_BROWSABLE).apply {
                addDataScheme("https")
                addDataScheme("http")
            },
        )
        assertEquals(listOf(Fit.Suggested, Fit.No, Fit.Suggested), fits("tr.example.gezgin"))
    }

    @Test fun anAppThatOpensOnlyItsOwnSiteIsNoBrowser() {
        install(
            "eg.example.shop",
            answers = filter(Intent.ACTION_VIEW, Intent.CATEGORY_BROWSABLE).apply {
                addDataScheme("https")
                addDataAuthority("shop.example.eg", null)
            },
        )
        assertEquals(listOf(Fit.More, Fit.More, Fit.More), fits("eg.example.shop"))
    }

    @Test fun aShopWithAWebScreenIsSuggestedForTheFilterOnly() {
        install("id.example.toko", screens = listOf("MainActivity", "PromoWebViewActivity"))
        assertEquals(listOf(Fit.Suggested, Fit.More, Fit.More), fits("id.example.toko"))
    }

    @Test fun aSocialAppNobodyListedIsKnownByItsCategory() {
        install("br.example.amigos", category = ApplicationInfo.CATEGORY_SOCIAL)
        assertEquals(listOf(Fit.Suggested, Fit.Suggested, Fit.Suggested), fits("br.example.amigos"))
    }

    @Test fun aKnownAppThatSaysNothingIsSuggested() {
        install("com.kakao.talk")
        assertEquals(listOf(Fit.Suggested, Fit.Suggested, Fit.Suggested), fits("com.kakao.talk"))
    }

    @Test fun theCalculatorOfThePhoneIsLeftOutAndOneFromTheStoreIsNot() {
        install("com.maker.calculator", system = true, answers = filter(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
        // May be a place to hide pictures or a browser.
        install("com.vault.calculator", answers = filter(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
        assertEquals(listOf(Fit.No, Fit.No, Fit.No), fits("com.maker.calculator"))
        assertEquals(listOf(Fit.More, Fit.More, Fit.More), fits("com.vault.calculator"))
    }

    @Test fun settingsAndACameraThatCallsItselfAPictureAppAreLeftOut() {
        install(
            "com.maker.settings",
            screens = listOf("Main", "HelpWebViewActivity"),
            system = true,
            answers = filter(android.provider.Settings.ACTION_SETTINGS),
        )
        install(
            "com.maker.camera",
            system = true,
            category = ApplicationInfo.CATEGORY_IMAGE,
            answers = filter(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        assertEquals(listOf(Fit.No, Fit.No, Fit.No), fits("com.maker.settings"))
        assertEquals(listOf(Fit.No, Fit.No, Fit.No), fits("com.maker.camera"))
    }

    @Test fun aGalleryThatIsTheCameraTooIsForTheCover() {
        install("com.maker.gallery3d", system = true, internet = false, answers = filter(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY))
        pm.addIntentFilterForActivity(
            ComponentName("com.maker.gallery3d", "com.maker.gallery3d.MainActivity"),
            filter(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        assertEquals(listOf(Fit.No, Fit.No, Fit.Suggested), fits("com.maker.gallery3d"))
    }

    @Test fun aPhoneAppWithANewsFeedCanStillBeChosen() {
        install("com.maker.callerid", screens = listOf("DialActivity", "FeedWebViewActivity"), system = true, answers = filter(Intent.ACTION_DIAL))
        assertEquals(listOf(Fit.More, Fit.More, Fit.More), fits("com.maker.callerid"))
    }

    @Test fun aNewAppThatGetsTheInternetLaterJoinsAChosenFilterList() {
        val before = AppPrefsStore.prefs.value
        try {
            install("br.example.videos", internet = false, category = ApplicationInfo.CATEGORY_VIDEO)
            install("br.example.notes")
            AppPrefsStore.update { it.copy(filterApps = setOf("com.chosen")) }
            apps.forEach { FilterScope.joinIfSuggested(context, it.packageName, it.label) }
            assertEquals(setOf("com.chosen", "br.example.videos"), AppPrefsStore.prefs.value.filterApps)
        } finally {
            AppPrefsStore.update { before }
        }
    }

    @Test fun googleSearchStaysInTheFilterWhateverItAnswers() {
        val google = "com.google.android.googlequicksearchbox"
        install(google, system = true, answers = filter(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        assertEquals(setOf(google), FilterScope.suggested(context, apps))
        assertEquals(Fit.Suggested, fits(google).first())
    }

    @Test fun theGalleryOfThePhoneIsForTheCoverOnly() {
        install("com.maker.gallery", system = true, internet = false, answers = filter(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY))
        assertEquals(listOf(Fit.No, Fit.No, Fit.Suggested), fits("com.maker.gallery"))
    }

    @Test fun aPictureAppWithoutInternetIsNotCountedAsFiltered() {
        install("fr.example.photos", internet = false, category = ApplicationInfo.CATEGORY_IMAGE)
        assertEquals(emptySet<String>(), FilterScope.suggested(context, apps))
        assertEquals(listOf(Fit.No, Fit.No, Fit.Suggested), fits("fr.example.photos"))
    }

    @Test fun anAppAndroidDoesNotAnswerAboutStaysOnOffer() {
        apps += AppInfo("Gone", "com.example.gone")
        assertEquals(listOf(Fit.More, Fit.More, Fit.More), fits("com.example.gone"))
    }
}
