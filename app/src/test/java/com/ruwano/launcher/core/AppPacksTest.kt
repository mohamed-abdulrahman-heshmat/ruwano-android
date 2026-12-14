package com.ruwano.launcher.core

import com.ruwano.launcher.core.AppPacks.Pack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPacksTest {
    private fun app(label: String, pkg: String) = AppInfo(label, pkg)

    private val phone = listOf(
        app("Phone", "com.android.dialer"),
        app("Messages", "com.google.android.apps.messaging"),
        app("WhatsApp", "com.whatsapp"),
        app("Telegram", "org.telegram.messenger"),
        app("Classroom", "com.google.android.apps.classroom"),
        app("Translate", "com.google.android.apps.translate"),
        app("CIB Egypt", "com.cib.mobile"),
        app("Banque Misr", "com.bm.mobile"),
        app("InstaPay", "com.egyptianbanks.instapay"),
        app("PayPal", "com.paypal.android.p2pmobile"),
        app("محفظة فودافون", "com.vf.cash"),
        app("البنك الأهلي", "com.nbe.app"),
        app("Display settings", "com.example.display"),
        app("Play Store", "com.android.vending"),
        app("YouTube", "com.google.android.youtube"),
        app("Cash Frenzy Casino", "com.example.slots"),
        app("My موبايل", "com.example.carrier"),
    )

    private fun names(pack: Pack, roles: Set<String> = emptySet()) = AppPacks.members(pack, phone, roles).map { it.label }

    @Test
    fun callsHoldsThePhonesOwnRolesAndMessaging() {
        assertEquals(listOf("Phone", "Messages", "WhatsApp"), names(Pack.Calls, setOf("com.android.dialer")))
    }

    @Test
    fun appsNoFilterCanSeeInsideAreNeverInAPack() {
        // Even when the phone names Telegram for a role, it stays a choice made one by one.
        assertTrue("Telegram" !in names(Pack.Calls, setOf("org.telegram.messenger")))
    }

    @Test
    fun studyHoldsSchoolAndHomeworkApps() {
        assertEquals(listOf("Classroom", "Translate"), names(Pack.Study))
    }

    @Test
    fun moneyFindsBanksAndWalletsByName() {
        assertEquals(
            listOf("CIB Egypt", "Banque Misr", "InstaPay", "PayPal", "محفظة فودافون", "البنك الأهلي"),
            names(Pack.Money),
        )
    }

    @Test
    fun moneyDoesNotTakeWordsThatOnlyContainPay() {
        val money = names(Pack.Money)
        assertTrue("Display settings" !in money && "Play Store" !in money && "YouTube" !in money)
    }

    @Test
    fun moneyLeavesOutGamesAndArabicWordsThatOnlyContainAMoneyWord() {
        val money = names(Pack.Money)
        assertTrue("Cash Frenzy Casino" !in money && "My موبايل" !in money)
    }
}
