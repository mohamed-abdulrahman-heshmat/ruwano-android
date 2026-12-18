package com.ruwano.launcher.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Edge cases of the filter's wire code: names that could pass for other names, damaged packets, the IP framing. */
class DnsWireEdgesTest {

    /** A standard query with the given raw question bytes (labels, root, type, class). */
    private fun rawQuery(question: ByteArray, qdCount: Int = 1, flags: Int = 0x0100): ByteArray {
        val header = byteArrayOf(0x12, 0x34, (flags shr 8).toByte(), flags.toByte(), 0, qdCount.toByte(), 0, 0, 0, 0, 0, 0)
        return header + question
    }

    private val typeAClassIn = byteArrayOf(0, 1, 0, 1)

    @Test fun aDotInsideALabelIsNotReadAsAName() {
        // One label "bank.com": its answer would be cached for the real bank.com.
        val label = "bank.com".toByteArray(Charsets.US_ASCII)
        val q = rawQuery(byteArrayOf(label.size.toByte()) + label + byteArrayOf(0) + typeAClassIn)
        assertNull(DnsPacket.parseQuestion(q))
    }

    @Test fun aByteBeyondAsciiInALabelIsNotReadAsAName() {
        val q = rawQuery(byteArrayOf(3, 'a'.code.toByte(), 0xC3.toByte(), 'b'.code.toByte(), 0) + typeAClassIn)
        assertNull(DnsPacket.parseQuestion(q))
    }

    @Test fun aQuestionThatPointsElsewhereIsNotRead() {
        // A compression pointer in the question: a query never has one.
        val q = rawQuery(byteArrayOf(0xC0.toByte(), 0x0C) + typeAClassIn + byteArrayOf(0))
        assertNull(DnsPacket.parseQuestion(q))
    }

    @Test fun aLabelThatRunsPastTheEndIsNotRead() {
        val q = rawQuery(byteArrayOf(40, 'a'.code.toByte(), 'b'.code.toByte(), 0) + typeAClassIn)
        assertNull(DnsPacket.parseQuestion(q))
    }

    @Test fun aQuestionWithoutTypeAndClassIsNotRead() {
        val full = DnsPacket.query(1, "a.com", DnsPacket.TYPE_A)
        assertNull(DnsPacket.parseQuestion(full, full.size - 1))
        assertNotNull(DnsPacket.parseQuestion(full, full.size))
    }

    @Test fun onlyASingleQuestionIsRead() {
        val one = DnsPacket.query(1, "a.com", DnsPacket.TYPE_A)
        val two = one.copyOf()
        two[5] = 2
        val none = one.copyOf()
        none[5] = 0
        assertNull(DnsPacket.parseQuestion(two))
        assertNull(DnsPacket.parseQuestion(none))
    }

    @Test fun aLengthPastTheArrayIsRefusedNotThrown() {
        val q = DnsPacket.query(1, "a.com", DnsPacket.TYPE_A)
        assertNull(DnsPacket.parseQuestion(q, q.size + 10))
        assertEquals(emptyList<DnsAddress>(), DnsPacket.addresses(q, q.size + 1))
        assertNull(DnsPacket.minAnswerTtl(q, q.size + 1))
        assertTrue(DnsPacket.capTtl(q, 60, q.size + 1) === q)
    }

    @Test fun bytesAfterTheGivenLengthAreIgnored() {
        // The tunnel reads into a larger buffer: only the first [len] bytes are the packet.
        val q = DnsPacket.query(1, "Example.COM", DnsPacket.TYPE_AAAA)
        val buffer = q + ByteArray(64) { 0x41 }
        val parsed = DnsPacket.parseQuestion(buffer, q.size)!!
        assertEquals("example.com", parsed.name)
        assertEquals(DnsPacket.TYPE_AAAA, parsed.type)
        assertEquals(1, parsed.qclass)
        assertEquals(q.size, parsed.end)
    }

    @Test fun theRootNameIsAnEmptyNameAndAllowed() {
        val q = rawQuery(byteArrayOf(0) + typeAClassIn)
        assertEquals(17, q.size)
        val parsed = DnsPacket.parseQuestion(q)!!
        assertEquals("", parsed.name)
        assertEquals(DnsDecision.Allow, DnsRules.decide(parsed.name, Mode.Guardian))
    }

    @Test fun aQueryForALabelOverSixtyThreeBytesIsRefused() {
        val long = "a".repeat(DnsPacket.MAX_LABEL + 1)
        val threw = runCatching { DnsPacket.query(1, "$long.com", DnsPacket.TYPE_A) }.isFailure
        assertTrue(threw)
        val longest = "a".repeat(DnsPacket.MAX_LABEL)
        assertEquals("$longest.com", DnsPacket.parseQuestion(DnsPacket.query(1, "$longest.com", DnsPacket.TYPE_A))!!.name)
    }

    @Test fun emptyLabelsAndATrailingDotAreLeftOutOfAQuery() {
        val q = DnsPacket.query(1, "a..example.com.", DnsPacket.TYPE_A)
        assertEquals("a.example.com", DnsPacket.parseQuestion(q)!!.name)
    }

    @Test fun aRefusalKeepsTheRecursionBitAndTheQuestion() {
        val withRd = DnsPacket.query(0x0102, "x.org", DnsPacket.TYPE_A)
        val parsed = DnsPacket.parseQuestion(withRd)!!
        val r = DnsPacket.refuse(withRd, parsed, DnsPacket.RCODE_SERVFAIL)
        assertEquals(0x81, r[2].toInt() and 0xFF)
        assertEquals(DnsPacket.RCODE_SERVFAIL, DnsPacket.rcode(r))
        assertEquals(parsed.end, r.size)
        assertEquals(0, r[7].toInt()) // no answers
        val noRd = withRd.copyOf()
        noRd[2] = 0
        assertEquals(0x80, DnsPacket.refuse(noRd, parsed, DnsPacket.RCODE_NXDOMAIN)[2].toInt() and 0xFF)
    }

    @Test fun anAnswerDropsTheQueriesExtraRecords() {
        // An EDNS query carries an extra record after the question; the answer must not count or keep it.
        val q = DnsPacket.query(5, "a.com", DnsPacket.TYPE_A)
        val parsed = DnsPacket.parseQuestion(q)!!
        val edns = q + byteArrayOf(0, 0, 41, 0x10, 0, 0, 0, 0, 0, 0, 0)
        edns[11] = 1
        val r = DnsPacket.answer(edns, parsed, listOf(DnsAddress(DnsPacket.TYPE_A, 60, byteArrayOf(1, 2, 3, 4))))
        assertEquals(0, r[11].toInt())
        assertEquals(1, DnsPacket.addresses(r).size)
    }

    @Test fun anAnswerTtlIsKeptInsideTheSignedRange() {
        val q = DnsPacket.query(5, "a.com", DnsPacket.TYPE_A)
        val parsed = DnsPacket.parseQuestion(q)!!
        val ip = byteArrayOf(1, 2, 3, 4)
        val r = DnsPacket.answer(
            q,
            parsed,
            listOf(DnsAddress(DnsPacket.TYPE_A, -5, ip), DnsAddress(DnsPacket.TYPE_A, 0xFFFF_FFFFL, ip)),
        )
        val back = DnsPacket.addresses(r)
        assertEquals(listOf(0L, 0x7FFF_FFFFL), back.map { it.ttl })
        assertEquals(0L, DnsPacket.minAnswerTtl(r))
    }

    @Test fun anIpv6AnswerRoundTrips() {
        val q = DnsPacket.query(9, "v6.example", DnsPacket.TYPE_AAAA)
        val parsed = DnsPacket.parseQuestion(q)!!
        val ip = ByteArray(16) { it.toByte() }
        val back = DnsPacket.addresses(DnsPacket.answer(q, parsed, listOf(DnsAddress(DnsPacket.TYPE_AAAA, 30, ip))))
        assertEquals(1, back.size)
        assertEquals(DnsPacket.TYPE_AAAA, back[0].type)
        assertArrayEquals(ip, back[0].data)
    }

    /** A response to "x.com" with the given answer records appended (owner names compressed to the question). */
    private fun response(vararg records: ByteArray, authority: Int = 0, additional: Int = 0): ByteArray {
        val q = DnsPacket.query(9, "x.com", DnsPacket.TYPE_A)
        val parsed = DnsPacket.parseQuestion(q)!!
        val out = java.io.ByteArrayOutputStream()
        out.write(q, 0, parsed.end)
        records.forEach { out.write(it) }
        val p = out.toByteArray()
        p[2] = 0x81.toByte()
        p[7] = (records.size - authority - additional).toByte()
        p[9] = authority.toByte()
        p[11] = additional.toByte()
        return p
    }

    private fun record(type: Int, ttl: Long, data: ByteArray): ByteArray = byteArrayOf(
        0xC0.toByte(), 0x0C, (type shr 8).toByte(), type.toByte(), 0, 1,
        (ttl shr 24).toByte(), (ttl shr 16).toByte(), (ttl shr 8).toByte(), ttl.toByte(),
        (data.size shr 8).toByte(), data.size.toByte(),
    ) + data

    @Test fun anAddressRecordOfTheWrongSizeIsLeftOut() {
        val p = response(
            record(DnsPacket.TYPE_A, 60, byteArrayOf(1, 2, 3)),
            record(DnsPacket.TYPE_AAAA, 60, byteArrayOf(1, 2, 3, 4)),
            record(DnsPacket.TYPE_A, 60, byteArrayOf(9, 9, 9, 9)),
        )
        val list = DnsPacket.addresses(p)
        assertEquals(1, list.size)
        assertArrayEquals(byteArrayOf(9, 9, 9, 9), list[0].data)
    }

    @Test fun aRecordCutShortKeepsTheAnswersBeforeIt() {
        val whole = response(record(DnsPacket.TYPE_A, 60, byteArrayOf(1, 2, 3, 4)), record(DnsPacket.TYPE_A, 60, byteArrayOf(5, 6, 7, 8)))
        val cut = whole.copyOf(whole.size - 2)
        val list = DnsPacket.addresses(cut)
        assertEquals(1, list.size)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), list[0].data)
        assertNull(DnsPacket.minAnswerTtl(cut))
        assertTrue(DnsPacket.capTtl(cut, 60) === cut)
    }

    @Test fun aResponseWithNoAnswersHasNoTtl() {
        assertNull(DnsPacket.minAnswerTtl(response()))
    }

    @Test fun theShortestTtlIsTheMinimumOverEveryAnswer() {
        val p = response(
            record(5, 900, byteArrayOf(0xC0.toByte(), 0x0C)),
            record(DnsPacket.TYPE_A, 45, byteArrayOf(1, 2, 3, 4)),
            record(DnsPacket.TYPE_A, 3_600, byteArrayOf(5, 6, 7, 8)),
        )
        assertEquals(45L, DnsPacket.minAnswerTtl(p))
    }

    @Test fun theCapReachesAuthorityRecordsButLeavesTheExtraRecordAlone() {
        // The extra (OPT) record's TTL field holds EDNS flags, not a time: changing it would break the answer.
        val opt = byteArrayOf(0, 0, 41, 0x10, 0, 0, 0x7F, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0, 0)
        val p = response(
            record(DnsPacket.TYPE_A, 86_400, byteArrayOf(1, 2, 3, 4)),
            record(6, 86_400, byteArrayOf(0xC0.toByte(), 0x0C)),
            opt,
            authority = 1,
            additional = 1,
        )
        val capped = DnsPacket.capTtl(p, 300)
        assertEquals(300L, DnsPacket.minAnswerTtl(capped))
        val authorityTtlAt = p.size - opt.size - 2 - 6
        assertEquals(300L, readU32(capped, authorityTtlAt))
        assertArrayEquals(opt, capped.copyOfRange(p.size - opt.size, p.size))
        // The original is not changed.
        assertEquals(86_400L, DnsPacket.minAnswerTtl(p))
    }

    @Test fun theCapNeverRaisesAShortTtl() {
        val p = response(record(DnsPacket.TYPE_A, 10, byteArrayOf(1, 2, 3, 4)))
        assertEquals(10L, DnsPacket.minAnswerTtl(DnsPacket.capTtl(p, 300)))
    }

    private fun readU32(p: ByteArray, i: Int): Long =
        ((p[i].toLong() and 0xFF) shl 24) or ((p[i + 1].toLong() and 0xFF) shl 16) or
            ((p[i + 2].toLong() and 0xFF) shl 8) or (p[i + 3].toLong() and 0xFF)

    // ---- IPv4 / UDP framing ----

    private fun ipv4Udp(payload: ByteArray, ihlWords: Int = 5): ByteArray {
        val ihl = ihlWords * 4
        val total = ihl + 8 + payload.size
        val p = ByteArray(total)
        p[0] = (0x40 or ihlWords).toByte()
        p[2] = (total shr 8).toByte()
        p[3] = total.toByte()
        p[8] = 64
        p[9] = 17
        byteArrayOf(10, 0, 0, 1).copyInto(p, 12)
        byteArrayOf(10, 0, 0, 2).copyInto(p, 16)
        p[ihl] = 0x30
        p[ihl + 1] = 0x39 // 12345
        p[ihl + 3] = 53
        val udp = 8 + payload.size
        p[ihl + 4] = (udp shr 8).toByte()
        p[ihl + 5] = udp.toByte()
        payload.copyInto(p, ihl + 8)
        return p
    }

    @Test fun ipOptionsMoveThePayloadAlong() {
        val payload = DnsPacket.query(3, "a.com", DnsPacket.TYPE_A)
        val p = ipv4Udp(payload, ihlWords = 6)
        val udp = IpUdp.parse(p, p.size)!!
        assertEquals(24 + 8, udp.payloadOffset)
        assertEquals(payload.size, udp.payloadLength)
        assertEquals(12345, udp.srcPort)
        assertEquals("a.com", DnsPacket.parseQuestion(p.copyOfRange(udp.payloadOffset, udp.payloadOffset + udp.payloadLength))!!.name)
    }

    @Test fun aHeaderShorterThanTwentyBytesIsNotRead() {
        val p = ipv4Udp(DnsPacket.query(3, "a.com", DnsPacket.TYPE_A))
        p[0] = 0x44
        assertNull(IpUdp.parse(p, p.size))
    }

    @Test fun anIpv6PacketIsNotRead() {
        val p = ipv4Udp(DnsPacket.query(3, "a.com", DnsPacket.TYPE_A))
        p[0] = 0x65
        assertNull(IpUdp.parse(p, p.size))
    }

    @Test fun aLaterFragmentIsNotRead() {
        val p = ipv4Udp(DnsPacket.query(3, "a.com", DnsPacket.TYPE_A))
        p[7] = 1 // fragment offset 8 bytes, no "more" flag
        assertNull(IpUdp.parse(p, p.size))
        val df = ipv4Udp(DnsPacket.query(3, "a.com", DnsPacket.TYPE_A))
        df[6] = 0x40 // "don't fragment" alone is a whole packet
        assertNotNull(IpUdp.parse(df, df.size))
    }

    @Test fun aUdpLengthThatDoesNotFitIsNotRead() {
        val big = ipv4Udp(DnsPacket.query(3, "a.com", DnsPacket.TYPE_A))
        big[24] = 0x7F
        assertNull(IpUdp.parse(big, big.size))
        val small = ipv4Udp(DnsPacket.query(3, "a.com", DnsPacket.TYPE_A))
        small[24] = 0
        small[25] = 7
        assertNull(IpUdp.parse(small, small.size))
    }

    @Test fun aPacketShorterThanTheLengthGivenIsNotRead() {
        val p = ipv4Udp(DnsPacket.query(3, "a.com", DnsPacket.TYPE_A))
        assertNull(IpUdp.parse(p, p.size + 1))
        assertNull(IpUdp.parse(ByteArray(27), 27))
    }

    @Test fun theChecksumMatchesAKnownHeader() {
        // The worked example from RFC 1071 style references: 4500 0073 0000 4000 4011 [b861] c0a8 0001 c0a8 00c7.
        val h = byteArrayOf(
            0x45, 0x00, 0x00, 0x73, 0x00, 0x00, 0x40, 0x00, 0x40, 0x11, 0x00, 0x00,
            0xC0.toByte(), 0xA8.toByte(), 0x00, 0x01, 0xC0.toByte(), 0xA8.toByte(), 0x00, 0xC7.toByte(),
        )
        assertEquals(0xB861, IpUdp.checksum(h, 0, 20))
        h[10] = 0xB8.toByte()
        h[11] = 0x61
        assertEquals(0, IpUdp.checksum(h, 0, 20))
    }

    @Test fun anOddLengthIsPaddedWithZero() {
        assertEquals(0xFFFF - 0x0100, IpUdp.checksum(byteArrayOf(1), 0, 1))
        assertEquals(IpUdp.checksum(byteArrayOf(9, 1, 2, 0), 1, 3), IpUdp.checksum(byteArrayOf(1, 2, 0), 0, 3))
    }

    @Test fun aReplyCarriesALargePayloadWhole() {
        val req = IpUdp.parse(ipv4Udp(ByteArray(10)), 38)!!
        val payload = ByteArray(1_400) { (it % 251).toByte() }
        val reply = IpUdp.reply(req, payload)
        val back = IpUdp.parse(reply, reply.size)!!
        assertEquals(1_400, back.payloadLength)
        assertArrayEquals(payload, reply.copyOfRange(back.payloadOffset, back.payloadOffset + back.payloadLength))
        assertEquals(reply.size, ((reply[2].toInt() and 0xFF) shl 8) or (reply[3].toInt() and 0xFF))
        assertEquals(0, IpUdp.checksum(reply, 0, 20))
    }

    // ---- Site names ----

    @Test fun aSiteNameIsTrimmedAndLowered() {
        assertEquals("example.com", SiteList.normalize("  .Example.COM. "))
        assertEquals("", SiteList.normalize(" ... "))
    }

    @Test fun suffixesStopAtTheLastTwoLabels() {
        assertEquals(listOf("a.b.example.com", "b.example.com", "example.com"), SiteList.suffixes("a.b.example.com"))
        assertEquals(listOf("example.com"), SiteList.suffixes("example.com"))
        assertEquals(listOf("localhost"), SiteList.suffixes("localhost"))
        assertEquals(listOf(""), SiteList.suffixes(""))
    }

    // ---- Rules at their edges ----

    @Test fun aNameIsJudgedWhateverItsCaseOrTrailingDot() {
        assertEquals(DnsDecision.Closed, DnsRules.decide("DNS.GOOGLE.", Mode.Test))
        assertEquals(DnsDecision.Rewrite("forcesafesearch.google.com"), DnsRules.decide("WWW.Google.Co.UK.", Mode.Test))
        assertEquals(DnsDecision.Canary, DnsRules.decide("C1F." + DnsRules.CANARY_NAME.uppercase(), Mode.Test))
    }

    @Test fun aLookalikeOfAResolverNameIsNotClosed() {
        assertEquals(DnsDecision.Allow, DnsRules.decide("dohmain.com", Mode.Test))
        assertEquals(DnsDecision.Allow, DnsRules.decide("mydns.google.example", Mode.Test))
        assertEquals(DnsDecision.Closed, DnsRules.decide("doh.example.net", Mode.Test))
        assertEquals(DnsDecision.Closed, DnsRules.decide("eu.dns.google", Mode.Test))
    }

    @Test fun googleIsRewrittenOnlyForItsOwnSearchNames() {
        assertEquals(DnsDecision.Allow, DnsRules.decide("google.com.evil.example", Mode.Test))
        assertEquals(DnsDecision.Allow, DnsRules.decide("mail.google.com", Mode.Test))
        assertEquals(DnsDecision.Rewrite("forcesafesearch.google.com"), DnsRules.decide("google.com.eg", Mode.Test))
    }

    @Test fun theAppAndPictureSitesCloseOnlyInGuardianMode() {
        assertEquals(DnsDecision.Closed, DnsRules.decide("i.imgur.com", Mode.Guardian))
        assertEquals(DnsDecision.Allow, DnsRules.decide("i.imgur.com", Mode.Test))
        assertEquals(DnsDecision.Closed, DnsRules.decide("tinder.com", Mode.Test))
    }
}
