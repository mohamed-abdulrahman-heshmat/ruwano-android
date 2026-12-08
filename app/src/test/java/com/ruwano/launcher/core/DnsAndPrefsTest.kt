package com.ruwano.launcher.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsAndPrefsTest {
    // ---- DNS packet ----

    @Test fun parsesQuestionName() {
        val q = DnsPacket.query(0x1234, "WWW.Example.com", DnsPacket.TYPE_A)
        val parsed = DnsPacket.parseQuestion(q)!!
        assertEquals("www.example.com", parsed.name)
        assertEquals(DnsPacket.TYPE_A, parsed.type)
        assertEquals(q.size, parsed.end)
    }

    @Test fun rejectsResponsesAndShortPackets() {
        val q = DnsPacket.query(1, "a.com", 1)
        val parsed = DnsPacket.parseQuestion(q)!!
        val resp = DnsPacket.refuse(q, parsed, DnsPacket.RCODE_NXDOMAIN)
        assertNull(DnsPacket.parseQuestion(resp))
        assertNull(DnsPacket.parseQuestion(ByteArray(5)))
    }

    @Test fun refuseSetsRcodeAndKeepsId() {
        val q = DnsPacket.query(0xBEEF, "bad.example", 1)
        val parsed = DnsPacket.parseQuestion(q)!!
        val resp = DnsPacket.refuse(q, parsed, DnsPacket.RCODE_NXDOMAIN)
        assertEquals(0xBEEF, DnsPacket.id(resp))
        assertEquals(DnsPacket.RCODE_NXDOMAIN, DnsPacket.rcode(resp))
        assertEquals(0x80, resp[2].toInt() and 0x80) // QR
    }

    @Test fun answerRoundTripsAddresses() {
        val q = DnsPacket.query(7, "www.google.com", DnsPacket.TYPE_A)
        val parsed = DnsPacket.parseQuestion(q)!!
        val ip = byteArrayOf(216.toByte(), 239.toByte(), 38, 120)
        val resp = DnsPacket.answer(q, parsed, listOf(DnsAddress(DnsPacket.TYPE_A, 300, ip)))
        assertEquals(0, DnsPacket.rcode(resp))
        val back = DnsPacket.addresses(resp)
        assertEquals(1, back.size)
        assertArrayEquals(ip, back[0].data)
        assertEquals(300L, back[0].ttl)
    }

    @Test fun addressesIgnoresCnameRecords() {
        // header: 1 question, 2 answers (CNAME then A), names compressed to the question at offset 12
        val q = DnsPacket.query(9, "x.com", DnsPacket.TYPE_A)
        val parsed = DnsPacket.parseQuestion(q)!!
        val out = java.io.ByteArrayOutputStream()
        out.write(q, 0, parsed.end)
        // CNAME answer with 2-byte rdata (not an address)
        out.write(byteArrayOf(0xC0.toByte(), 0x0C, 0, 5, 0, 1, 0, 0, 0, 60, 0, 2, 0xC0.toByte(), 0x0C))
        // A answer
        out.write(byteArrayOf(0xC0.toByte(), 0x0C, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 1, 2, 3, 4))
        val resp = out.toByteArray()
        resp[6] = 0
        resp[7] = 2
        val list = DnsPacket.addresses(resp)
        assertEquals(1, list.size)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), list[0].data)
    }

    @Test fun malformedAnswerDoesNotCrash() {
        val bad = ByteArray(40) { 0xFF.toByte() }
        assertTrue(DnsPacket.addresses(bad).size >= 0)
    }

    // ---- IP / UDP ----

    private fun udpPacket(payload: ByteArray, dstPort: Int = 53): ByteArray {
        val total = 28 + payload.size
        val p = ByteArray(total)
        p[0] = 0x45
        p[2] = (total shr 8).toByte(); p[3] = total.toByte()
        p[8] = 64; p[9] = 17
        byteArrayOf(10, 111, 34, 1).copyInto(p, 12)
        byteArrayOf(10, 111, 34, 2).copyInto(p, 16)
        p[20] = 0x9C.toByte(); p[21] = 0x40 // src port 40000
        p[22] = (dstPort shr 8).toByte(); p[23] = dstPort.toByte()
        val udp = 8 + payload.size
        p[24] = (udp shr 8).toByte(); p[25] = udp.toByte()
        payload.copyInto(p, 28)
        return p
    }

    @Test fun parsesUdpAndBuildsReply() {
        val payload = DnsPacket.query(1, "a.com", 1)
        val p = udpPacket(payload)
        val udp = IpUdp.parse(p, p.size)!!
        assertEquals(53, udp.dstPort)
        assertEquals(40000, udp.srcPort)
        assertEquals(payload.size, udp.payloadLength)
        val reply = IpUdp.reply(udp, byteArrayOf(1, 2, 3))
        val parsed = IpUdp.parse(reply, reply.size)!!
        assertEquals(40000, parsed.dstPort)
        assertEquals(53, parsed.srcPort)
        assertArrayEquals(byteArrayOf(10, 111, 34, 2), parsed.srcIp)
        assertArrayEquals(byteArrayOf(10, 111, 34, 1), parsed.dstIp)
        assertEquals(0, IpUdp.checksum(reply, 0, 20)) // a valid header sums to zero
    }

    @Test fun ignoresNonUdpAndFragments() {
        val p = udpPacket(DnsPacket.query(1, "a.com", 1))
        p[9] = 6
        assertNull(IpUdp.parse(p, p.size))
        val f = udpPacket(DnsPacket.query(1, "a.com", 1))
        f[6] = 0x20 // more fragments
        assertNull(IpUdp.parse(f, f.size))
    }

    // ---- DNS rules ----

    @Test fun safeSearchAndYoutubeAreRewritten() {
        assertEquals(DnsDecision.Rewrite("forcesafesearch.google.com"), DnsRules.decide("www.google.com", Mode.SelfLock))
        assertEquals(DnsDecision.Rewrite("forcesafesearch.google.com"), DnsRules.decide("www.google.com.eg", Mode.Guardian))
        assertEquals(DnsDecision.Rewrite("strict.bing.com"), DnsRules.decide("www.bing.com", Mode.SelfLock))
        assertEquals(DnsDecision.Rewrite("restrict.youtube.com"), DnsRules.decide("www.youtube.com", Mode.Guardian))
    }

    @Test fun otherSearchEnginesAndEncryptedDnsAreClosed() {
        assertEquals(DnsDecision.Closed, DnsRules.decide("duckduckgo.com", Mode.SelfLock))
        assertEquals(DnsDecision.Closed, DnsRules.decide("html.duckduckgo.com", Mode.SelfLock))
        assertEquals(DnsDecision.Closed, DnsRules.decide("dns.google", Mode.Guardian))
        assertEquals(DnsDecision.Closed, DnsRules.decide("use-application-dns.net", Mode.SelfLock))
    }

    @Test fun appPacksCloseOnlyInGuardianMode() {
        assertEquals(DnsDecision.Closed, DnsRules.decide("web.telegram.org", Mode.Guardian))
        assertEquals(DnsDecision.Closed, DnsRules.decide("i.imgur.com", Mode.Guardian))
        assertEquals(DnsDecision.Allow, DnsRules.decide("web.telegram.org", Mode.SelfLock))
    }

    @Test fun unrelatedDomainsAreAllowed() {
        assertEquals(DnsDecision.Allow, DnsRules.decide("example.org", Mode.Guardian))
        assertEquals(DnsDecision.Allow, DnsRules.decide("notreddit.com", Mode.Guardian)) // suffix needs a dot boundary
        assertEquals(DnsDecision.Allow, DnsRules.decide("", Mode.Guardian))
    }

    // ---- App prefs ----

    private fun app(pkg: String, essential: Boolean = false) = AppInfo(pkg, pkg, essential)

    @Test fun prefsRoundTrip() {
        val p = AppPrefs()
            .toggleFavorite("a.b").toggleFavorite("c.d")
            .hide("h.h").setAllowed("g.g", true).markSeen(listOf("a.b", "c.d"))
            .pause("p.p", 60_000, 1_000)
            .startStepAway(15, 5_000).startCounter(9_000)
        assertEquals(p, AppPrefsCodec.decode(AppPrefsCodec.encode(p)))
    }

    @Test fun decodeToleratesGarbage() {
        assertEquals(AppPrefs(), AppPrefsCodec.decode(null))
        assertEquals(AppPrefs(), AppPrefsCodec.decode("\u0000garbage\nno equals here"))
        val p = AppPrefsCodec.decode("pause=x:notanumber,y:77\naway=oops")
        assertEquals(mapOf("y" to 77L), p.pausedUntil)
        assertNull(p.stepAwayUntil)
    }

    @Test fun favoritesAreCapped() {
        var p = AppPrefs()
        repeat(AppPrefs.MAX_FAVORITES + 3) { p = p.toggleFavorite("app$it") }
        assertEquals(AppPrefs.MAX_FAVORITES, p.favorites.size)
        assertEquals(AppPrefs.MAX_FAVORITES - 1, p.toggleFavorite("app0").favorites.size)
    }

    @Test fun aFavoriteMovesOnePlaceUpOnHome() {
        val p = AppPrefs().toggleFavorite("a").toggleFavorite("b").toggleFavorite("c")
        assertEquals(listOf("a", "c", "b"), p.moveFavoriteUp("c").favorites)
        assertEquals(listOf("b", "a", "c"), p.moveFavoriteUp("b").favorites)
        // The first stays first; an app that is not a favorite changes nothing.
        assertEquals(p, p.moveFavoriteUp("a"))
        assertEquals(p, p.moveFavoriteUp("x"))
    }

    @Test fun aFavoriteHomeDoesNotShowIsPassedOverWhenMovingUp() {
        // "b" is saved but not on Home (paused out of the list): "c" goes above "a", the one Home shows above it.
        val p = AppPrefs().toggleFavorite("a").toggleFavorite("b").toggleFavorite("c")
        assertEquals(listOf("c", "a", "b"), p.moveFavoriteUp("c", shown = listOf("a", "c")).favorites)
    }

    @Test fun pauseIsCappedAtThirtyDaysAndExpires() {
        val p = AppPrefs().pause("x", Long.MAX_VALUE / 4, 1_000)
        assertEquals(1_000 + AppPrefs.MAX_PAUSE_MS, p.pausedUntil["x"])
        val short = AppPrefs().pause("x", 5_000, 1_000)
        assertEquals(6_000L, short.pausedUntil("x", 2_000))
        assertNull(short.pausedUntil("x", 6_000))
    }

    @Test fun stepAwayAcceptsOnlyListedMinutes() {
        assertTrue(AppPrefs().startStepAway(30, 0).stepAwayActive(1))
        assertFalse(AppPrefs().startStepAway(7, 0).stepAwayActive(1))
        assertFalse(AppPrefs().startStepAway(15, 0).stepAwayActive(15 * 60_000L))
    }

    @Test fun counterDays() {
        assertNull(AppPrefs().counterDays(10))
        assertEquals(2L, AppPrefs().startCounter(0).counterDays(2 * 86_400_000L + 5))
        assertEquals(0L, AppPrefs().startCounter(100).counterDays(50)) // clock went backwards
    }

    @Test fun pruneDropsRemovedAppsAndExpiredPauses() {
        val p = AppPrefs().toggleFavorite("gone").toggleFavorite("here")
            .pause("here", 10, 0).pause("gone", 1_000_000, 0).setAllowed("gone", true)
        val pruned = p.prune(setOf("here"), nowMs = 100)
        assertEquals(listOf("here"), pruned.favorites)
        // The expired pause goes; the pause of an app that is gone stays, so a reinstall does not end it.
        assertEquals(setOf("gone"), pruned.pausedUntil.keys)
        assertTrue(pruned.allowed.isEmpty())
    }

    @Test fun reinstallKeepsHideAndPause() {
        val p = AppPrefs().hide("game").pause("video", 3_600_000, 0)
        val back = p.prune(emptySet(), nowMs = 1).prune(setOf("game", "video"), nowMs = 2)
        assertTrue("game" in back.hidden)
        assertTrue("video" in back.pausedUntil)
    }

    // ---- Visibility ----

    @Test fun guardianSeesApprovedOnlyPhoneAndCameraIncluded() {
        val apps = listOf(app("phone", essential = true), app("game"), app("school"))
        val prefs = AppPrefs().setAllowed("school", true)
        val listed = AppVisibility.listed(apps, prefs, Mode.Guardian, gateHealthy = true, nowMs = 0)
        assertEquals(listOf("school"), listed.map { it.packageName })
        val withPhone = prefs.setAllowed("phone", true)
        assertEquals(listOf("phone", "school"), AppVisibility.listed(apps, withPhone, Mode.Guardian, true, 0).map { it.packageName })
    }

    @Test fun guardianGateClosesApprovedAppsButNotPhoneCameraOrSettings() {
        val prefs = AppPrefs().setAllowed("school", true).setAllowed("phone", true)
        assertEquals(Decision.GateClosed, AppVisibility.decide(app("school"), prefs, Mode.Guardian, false, 0))
        assertEquals(Decision.Open, AppVisibility.decide(app("phone", true), prefs, Mode.Guardian, false, 0))
    }

    @Test fun selfLockShowsAllExceptHiddenAndShowsPause() {
        val apps = listOf(app("a"), app("b"), app("c"))
        val prefs = AppPrefs().hide("b").pause("c", 10_000, 0)
        val listed = AppVisibility.listed(apps, prefs, Mode.SelfLock, gateHealthy = false, nowMs = 5)
        assertEquals(listOf("a", "c"), listed.map { it.packageName })
        assertEquals(Decision.ShowPause, AppVisibility.decide(app("c"), prefs, Mode.SelfLock, false, 5))
        assertEquals(Decision.Open, AppVisibility.decide(app("c"), prefs, Mode.SelfLock, false, 20_000))
    }

    @Test fun showingAnAppWorksInTheModeItIsShownIn() {
        val apps = listOf(app("a"), app("b"))
        val hiddenInSelfLock = AppPrefs().hide("b")
        // Guardian: approving shows it at once, with no trip back to Self-lock.
        val approved = hiddenInSelfLock.setAllowed("a", true).setAllowed("b", true)
        assertEquals(listOf("a", "b"), AppVisibility.listed(apps, approved, Mode.Guardian, true, 0).map { it.packageName })
        // Self-lock: still hidden until shown from the Hidden apps page, then listed.
        assertEquals(listOf("a"), AppVisibility.listed(apps, approved, Mode.SelfLock, true, 0).map { it.packageName })
        assertEquals(listOf("a", "b"), AppVisibility.listed(apps, approved.unhide("b"), Mode.SelfLock, true, 0).map { it.packageName })
    }

    @Test fun phoneCameraAndSettingsCanBeHiddenAndPaused() {
        val phone = app("phone", true)
        assertEquals(Decision.Hidden, AppVisibility.decide(phone, AppPrefs().hide("phone"), Mode.SelfLock, true, 5))
        assertEquals(Decision.ShowPause, AppVisibility.decide(phone, AppPrefs().pause("phone", 10_000, 0), Mode.SelfLock, true, 5))
    }

    @Test fun updateKeepsPhoneCameraAndSettingsOnAChildsApprovedList() {
        val before = AppPrefs().setAllowed("school", true)
        assertFalse(before.essentialsKept)
        val kept = before.keepEssentials(setOf("phone", "camera", "settings"))
        assertEquals(setOf("school", "phone", "camera", "settings"), kept.allowed)
        assertTrue(kept.essentialsKept)
        // Saved and read back: the flag stays, so a child's own later removal of Phone is not undone.
        val again = AppPrefsCodec.decode(AppPrefsCodec.encode(kept))
        assertTrue(again.essentialsKept)
        assertFalse(AppPrefsCodec.decode("fav=\\n").essentialsKept)
    }

    @Test fun recentlyInstalledIsEmptyUntilSeeded() {
        val apps = listOf(app("a"), app("b"))
        assertTrue(AppVisibility.recentlyInstalled(apps, AppPrefs()).isEmpty())
        val seeded = AppPrefs().markSeen(listOf("a"))
        assertEquals(listOf("b"), AppVisibility.recentlyInstalled(apps, seeded).map { it.packageName })
    }

    @Test fun favoritesKeepChosenOrderAndSkipUnlisted() {
        val listed = listOf(app("a"), app("b"))
        val prefs = AppPrefs().toggleFavorite("b").toggleFavorite("zzz").toggleFavorite("a")
        assertEquals(listOf("b", "a"), AppVisibility.favorites(listed, prefs).map { it.packageName })
        assertNotNull(prefs)
    }

    @Test fun onlyTheFilterAnswersItsCheckName() {
        assertEquals(DnsDecision.Canary, DnsRules.decide(DnsRules.CANARY_NAME, Mode.SelfLock))
        assertEquals(DnsDecision.Canary, DnsRules.decide(DnsRules.CANARY_NAME.uppercase() + ".", Mode.Guardian))
        // ".invalid" never resolves elsewhere, so a real answer cannot be mistaken for the filter's.
        assertTrue(DnsRules.CANARY_NAME.endsWith(".invalid"))
        assertEquals(4, DnsRules.CANARY_ADDRESS.size)
    }

    @Test fun eachCheckAsksANameOfItsOwnThatOnlyTheFilterAnswers() {
        val first = DnsRules.canaryName(1L)
        val second = DnsRules.canaryName(2L)
        assertTrue(first != second)
        assertEquals(DnsDecision.Canary, DnsRules.decide(first, Mode.SelfLock))
        assertEquals(DnsDecision.Canary, DnsRules.decide(second.uppercase(), Mode.Guardian))
        assertTrue(first.endsWith(".invalid"))
        // Only a name under the check's own: one that merely ends the same way is not it.
        assertEquals(DnsDecision.Allow, DnsRules.decide("x" + DnsRules.CANARY_NAME, Mode.SelfLock))
    }
}
