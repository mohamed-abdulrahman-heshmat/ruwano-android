package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Encrypted resolvers a browser or Private DNS could be set to: closed by name, routed into the tunnel by address. */
class EncryptedDnsTest {
    @Test fun currentEncryptedResolverNamesAreClosed() {
        for (host in listOf(
            "dns11.quad9.net", "dns.adguard-dns.com", "abc123.dns.nextdns.io", "x.dns.controld.com", "doh.dns.sb",
            "dns.alidns.com", "doh.pub", "private.canadianshield.cira.ca", "doh.familyshield.opendns.com",
            "adblock.dns.mullvad.net", "_dns.resolver.arpa", "odvr.nic.cz", "dot.sb", "ordns.he.net",
            "doh.example-resolver.net", "dot.example-resolver.net",
        )) {
            assertEquals(host, DnsDecision.Closed, DnsRules.decide(host, Mode.SelfLock))
        }
    }

    @Test fun ruwanosOwnResolverIsNeverRoutedIntoTheTunnel() {
        val routed = DnsRules.PUBLIC_RESOLVERS_V4 + DnsRules.PUBLIC_RESOLVERS_V6
        assertTrue(DnsRules.RESOLVER_ADDRESSES.none { it in routed })
        assertTrue("1.1.1.1" in routed && "8.8.8.8" in routed && "2606:4700:4700::1111" in routed)
    }

    @Test fun answersAreKeptAtMostTwoMinutes() {
        val query = DnsPacket.query(7, "example.com", DnsPacket.TYPE_A)
        val q = DnsPacket.parseQuestion(query)!!
        val long = DnsPacket.answer(query, q, listOf(DnsAddress(DnsPacket.TYPE_A, 86_400, byteArrayOf(1, 2, 3, 4))))
        assertEquals(120L, DnsPacket.minAnswerTtl(DnsPacket.capTtl(long, 120)))
        val short = DnsPacket.answer(query, q, listOf(DnsAddress(DnsPacket.TYPE_A, 30, byteArrayOf(1, 2, 3, 4))))
        assertEquals(30L, DnsPacket.minAnswerTtl(DnsPacket.capTtl(short, 120)))
        // A packet that cannot be read is passed on as it is.
        val broken = byteArrayOf(1, 2, 3)
        assertTrue(DnsPacket.capTtl(broken, 120) === broken)
    }
}
