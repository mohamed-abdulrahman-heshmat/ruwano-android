package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserRulesTest {
    @Test fun webAddressesGetHttps() {
        assertEquals("https://example.com", BrowserRules.toUrl("example.com"))
        assertEquals("http://example.com/a", BrowserRules.toUrl("http://example.com/a"))
        assertEquals("https://example.com:8080/x", BrowserRules.toUrl("example.com:8080/x"))
    }

    @Test fun otherTextIsASearch() {
        assertEquals(BrowserRules.SEARCH_URL + "weather+today", BrowserRules.toUrl("weather today"))
        assertEquals(BrowserRules.SEARCH_URL + "cats", BrowserRules.toUrl("cats"))
    }

    @Test fun unsafeSchemesAreRefused() {
        assertNull(BrowserRules.toUrl("javascript:alert(1)"))
        assertNull(BrowserRules.toUrl("file:///sdcard/x"))
        assertNull(BrowserRules.toUrl("intent://x#Intent;end"))
        assertNull(BrowserRules.toUrl("   "))
    }

    @Test fun adHostsMatchOnDomainBoundary() {
        assertTrue(BrowserRules.isAdHost("ads.doubleclick.net"))
        assertTrue(BrowserRules.isAdHost("DoubleClick.net"))
        assertFalse(BrowserRules.isAdHost("notdoubleclick.net"))
        assertFalse(BrowserRules.isAdHost(null))
    }

    @Test fun imagesAreConcealedUnlessModelJudgedSafe() {
        assertTrue(BrowserRules.concealImage(modelReady = false, judgedSafe = true))
        assertTrue(BrowserRules.concealImage(modelReady = true, judgedSafe = null))
        assertTrue(BrowserRules.concealImage(modelReady = true, judgedSafe = false))
        assertFalse(BrowserRules.concealImage(modelReady = true, judgedSafe = true))
    }

    @Test fun filterPageEscapesAndCapsTheNote() {
        val html = BrowserRules.filterPage("T", "B", "<script>x</script>" + "a".repeat(400), rtl = true)
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("dir='rtl'"))
        assertTrue(html.length < 1500)
        assertFalse(BrowserRules.filterPage("T", "B", "  ", false).contains("class='n'"))
    }
}
