package com.ruwano.launcher.core

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A resolver that lives in the test: it reads each HTTP request the client writes and answers it. */
private class FakeResolver(val answer: (name: String, wire: ByteArray) -> ByteArray?) {
    val dials = ArrayList<String>()
    val requests = ArrayList<String>()
    val bodies = ArrayList<ByteArray>()
    val down = HashSet<String>()
    var status = 200
    var chunked = false
    var closeAfterEach = false

    /** A close that fails the way Android fails a TLS close on the main thread. */
    var closeThrows = false

    /** Connections the fake has silently closed, as a resolver does with ones that sat unused. */
    val dead = HashSet<Conn>()
    val open = ArrayList<Conn>()

    inner class Conn : DohConnection {
        private val written = ByteArrayOutputStream()
        private var pending = ByteArray(0)
        private var at = 0
        var closed = false
        override val output = written
        override val input = object : InputStream() {
            override fun read(): Int {
                if (this@Conn in dead) throw IOException("closed by the resolver")
                if (at >= pending.size) serve()
                if (at >= pending.size) return -1
                return pending[at++].toInt() and 0xFF
            }
        }

        private fun serve() {
            val raw = written.toByteArray()
            written.reset()
            if (raw.isEmpty()) return
            val text = String(raw, Charsets.ISO_8859_1)
            val split = text.indexOf("\r\n\r\n")
            requests += text.substring(0, split)
            val body = raw.copyOfRange(split + 4, raw.size)
            bodies += body
            val name = DnsPacket.parseQuestion(body)?.name.orEmpty()
            val dns = answer(name, body) ?: ByteArray(0)
            val head = StringBuilder("HTTP/1.1 $status OK\r\nContent-Type: application/dns-message\r\n")
            if (closeAfterEach) head.append("Connection: close\r\n")
            pending = if (chunked) {
                head.append("Transfer-Encoding: chunked\r\n\r\n")
                val half = dns.size / 2
                head.toString().toByteArray() + "%x\r\n".format(half).toByteArray() + dns.copyOfRange(0, half) + "\r\n".toByteArray() +
                    "%x\r\n".format(dns.size - half).toByteArray() + dns.copyOfRange(half, dns.size) + "\r\n0\r\n\r\n".toByteArray()
            } else {
                head.append("Content-Length: ${dns.size}\r\n\r\n")
                head.toString().toByteArray() + dns
            }
            at = 0
        }

        override fun readTimeout(ms: Int) = Unit
        override fun close() {
            closed = true
            check(!closeThrows) { "NetworkOnMainThreadException" }
        }
    }

    val dialer = DohDialer { address, _ ->
        dials += address
        if (address in down) throw IOException("unreachable")
        Conn().also { open += it }
    }
}

class DohClientTest {
    private val host = "family.example"
    private var clock = 0L

    private fun query(name: String, id: Int = 0x4242) = DnsPacket.query(id, name, DnsPacket.TYPE_A)

    /** An answer with one address and [ttl] seconds to live. */
    private fun answerTo(wire: ByteArray, ttl: Long = 60, last: Int = 7): ByteArray {
        val q = DnsPacket.parseQuestion(wire)!!
        return DnsPacket.answer(wire, q, listOf(DnsAddress(DnsPacket.TYPE_A, ttl, byteArrayOf(93, 184.toByte(), 216.toByte(), last.toByte()))))
    }

    private fun client(r: FakeResolver, addresses: List<String> = listOf("10.0.0.1", "10.0.0.2")) =
        DohClient(r.dialer, addresses, host) { clock }

    @Test fun onlyARealAnswerSaysThatTheResolverIsReached() {
        val r = FakeResolver { _, wire -> answerTo(wire) }
        val told = ArrayList<Boolean>()
        val c = DohClient(r.dialer, listOf("10.0.0.1"), host, { told += it }) { clock }
        c.resolve(query("a.example"))
        assertEquals(listOf(true), told)
        r.down += "10.0.0.1"
        r.dead += r.open
        // From memory while the network is gone: nothing is said about the resolver.
        assertNotNull(c.resolve(query("a.example")))
        assertEquals(listOf(true), told)
        // Twice: the open connection that died says nothing about the address, the refused new one does.
        repeat(2) { assertNull(c.resolve(query("a.example"), fresh = true)) }
        assertEquals(listOf(true, false, false), told)
        // The address rests now: a page's lookup does not ask, a check does and sees that the resolver is back.
        r.down.clear()
        assertNull(c.resolve(query("b.example")))
        assertEquals(listOf(true, false, false), told)
        assertNotNull(c.resolve(query("a.example"), fresh = true))
        assertEquals(listOf(true, false, false, true), told)
    }

    @Test fun aLookupOfTheLastNetworkSaysNothingAboutTheNewOne() {
        val told = ArrayList<Boolean>()
        var dials = 0
        var moveDuringDial: (() -> Unit)? = null
        val r = FakeResolver { _, wire -> answerTo(wire) }
        val dialer = DohDialer { address, ms ->
            dials++
            moveDuringDial?.let {
                moveDuringDial = null
                it()
                throw IOException("the old network is gone")
            }
            r.dialer.open(address, ms)
        }
        val c = DohClient(dialer, listOf("10.0.0.1"), host, { told += it }) { clock }
        moveDuringDial = { c.networkChanged() }
        assertNull(c.resolve(query("a.example")))
        assertEquals(emptyList<Boolean>(), told)
        // And the address does not rest on the new one.
        assertNotNull(c.resolve(query("a.example")))
        assertEquals(listOf(true), told)
        assertEquals(2, dials)
    }

    @Test fun aLookupIsPostedEncryptedAndTheAnswerCarriesTheCallersId() {
        val r = FakeResolver { _, wire -> answerTo(wire) }
        val got = client(r).resolve(query("example.com", id = 0x1234))
        assertNotNull(got)
        assertEquals(0x1234, DnsPacket.id(got!!))
        assertEquals(1, DnsPacket.addresses(got).size)
        val head = r.requests.single()
        assertTrue(head.startsWith("POST /dns-query HTTP/1.1\r\n"))
        assertTrue(head.contains("Host: $host\r\n"))
        assertTrue(head.contains("Content-Type: application/dns-message"))
        assertTrue(head.contains("Accept: application/dns-message"))
        // Nothing that names the phone or the app.
        assertEquals(false, head.contains("User-Agent", ignoreCase = true))
        // On the wire the id is 0 (RFC 8484); the question is unchanged.
        assertEquals(0, DnsPacket.id(r.bodies.single()))
        assertEquals("example.com", DnsPacket.parseQuestion(r.bodies.single())!!.name)
    }

    @Test fun aConnectionThatFailsToCloseNeverReachesTheCaller() {
        val r = FakeResolver { _, wire -> answerTo(wire) }
        val c = client(r)
        assertNotNull(c.resolve(query("example.com")))
        r.closeThrows = true
        c.close()
        assertTrue(r.open.single().closed)
    }

    @Test fun oneConnectionServesManyLookups() {
        val r = FakeResolver { _, wire -> answerTo(wire) }
        val c = client(r)
        listOf("a.example", "b.example", "c.example").forEach { assertNotNull(c.resolve(query(it))) }
        assertEquals(listOf("10.0.0.1"), r.dials)
    }

    @Test fun theBackupAddressIsUsedWhenTheFirstIsDownAndTheFirstRestsForAWhile() {
        val r = FakeResolver { _, wire -> answerTo(wire) }
        r.down += "10.0.0.1"
        val c = client(r)
        assertNotNull(c.resolve(query("a.example")))
        assertEquals(listOf("10.0.0.1", "10.0.0.2"), r.dials)
        // The next lookup does not pay for the dead address again.
        assertNotNull(c.resolve(query("b.example")))
        assertEquals(listOf("10.0.0.1", "10.0.0.2"), r.dials)
        // While the backup works it stays first: the dead address is not paid for every time its rest ends.
        clock += DohClient.RETRY_AFTER_MS + 1
        assertNotNull(c.resolve(query("c.example")))
        assertEquals(listOf("10.0.0.1", "10.0.0.2"), r.dials)
        // When the backup fails, the first address is tried again, and used when it is back.
        r.down.clear()
        r.down += "10.0.0.2"
        r.dead += r.open
        assertNotNull(c.resolve(query("d.example")))
        assertEquals("10.0.0.1", r.dials.last())
    }

    @Test fun aNetworkThatBlocksOneAddressFamilyIsAnsweredWithinOneLookup() {
        val r = FakeResolver { _, wire -> answerTo(wire) }
        r.down += listOf("1.1.1.3", "1.0.0.3")
        val c = client(r, DnsRules.RESOLVER_ADDRESSES)
        assertNotNull(c.resolve(query("a.example")))
        // IPv4 and IPv6 alternate: one dead IPv4 address, then the IPv6 one answers.
        assertEquals(listOf("1.1.1.3", "2606:4700:4700::1113"), r.dials)
        // Rests end, but the address that works is asked first: no new attempt at the dead ones.
        clock += DohClient.RETRY_AFTER_MS + 1
        assertNotNull(c.resolve(query("b.example")))
        assertEquals(listOf("1.1.1.3", "2606:4700:4700::1113"), r.dials)
    }

    @Test fun theResolverAddressesAreTheFamilyResolversOnly() {
        assertEquals(
            listOf("1.1.1.3", "2606:4700:4700::1113", "1.0.0.3", "2606:4700:4700::1003"),
            DnsRules.RESOLVER_ADDRESSES,
        )
        assertEquals("family.cloudflare-dns.com", DnsRules.RESOLVER_HOST)
    }

    @Test fun withNoResolverReachableItFailsAtOnceAndNeverFallsBackToAnythingElse() {
        val r = FakeResolver { _, wire -> answerTo(wire) }
        r.down += listOf("10.0.0.1", "10.0.0.2")
        val c = client(r)
        assertNull(c.resolve(query("a.example")))
        assertEquals(2, r.dials.size)
        // While both rest, a lookup fails without a single connection attempt: it cannot hang.
        assertNull(c.resolve(query("b.example")))
        assertEquals(2, r.dials.size)
        assertTrue(r.requests.isEmpty())
    }

    @Test fun aConnectionTheResolverClosedIsReplacedWithoutLosingTheLookup() {
        val r = FakeResolver { _, wire -> answerTo(wire) }
        val c = client(r)
        assertNotNull(c.resolve(query("a.example")))
        r.dead += r.open.single()
        assertNotNull(c.resolve(query("b.example")))
        assertEquals(listOf("10.0.0.1", "10.0.0.1"), r.dials)
        assertTrue(r.open.first().closed)
    }

    @Test fun anAnswerIsRememberedForItsTimeToLiveAndNotLonger() {
        val r = FakeResolver { _, wire -> answerTo(wire, ttl = 60) }
        val c = client(r)
        val first = c.resolve(query("example.com", id = 1))!!
        val second = c.resolve(query("EXAMPLE.com", id = 2))!!
        assertEquals(1, r.requests.size)
        assertEquals(2, DnsPacket.id(second))
        assertArrayEquals(first.copyOfRange(2, first.size), second.copyOfRange(2, second.size))
        clock += 61_000
        c.resolve(query("example.com", id = 3))
        assertEquals(2, r.requests.size)
    }

    @Test fun aLongTimeToLiveIsCutAndZeroIsNotRemembered() {
        val long = FakeResolver { _, wire -> answerTo(wire, ttl = 86_400) }
        val c = client(long)
        c.resolve(query("example.com"))
        clock += (DohClient.MAX_TTL_S + 1) * 1000
        c.resolve(query("example.com"))
        assertEquals(2, long.requests.size)
        val zero = FakeResolver { _, wire -> answerTo(wire, ttl = 0) }
        val c0 = client(zero)
        c0.resolve(query("example.com"))
        c0.resolve(query("example.com"))
        assertEquals(2, zero.requests.size)
    }

    @Test fun aFailureAnswerFromTheResolverIsPassedOnButNotRemembered() {
        val r = FakeResolver { _, wire -> DnsPacket.refuse(wire, DnsPacket.parseQuestion(wire)!!, DnsPacket.RCODE_SERVFAIL) }
        val c = client(r)
        assertEquals(DnsPacket.RCODE_SERVFAIL, DnsPacket.rcode(c.resolve(query("example.com"))!!))
        c.resolve(query("example.com"))
        assertEquals(2, r.requests.size)
    }

    @Test fun anHttpErrorOrAnEmptyBodyIsAFailure() {
        val error = FakeResolver { _, wire -> answerTo(wire) }.apply { status = 503 }
        assertNull(client(error, listOf("10.0.0.1")).resolve(query("example.com")))
        val empty = FakeResolver { _, _ -> null }
        assertNull(client(empty, listOf("10.0.0.1")).resolve(query("example.com")))
    }

    @Test fun aQueryTheResolverRefusesDoesNotRestTheAddress() {
        // A malformed query answered with 400, again and again, must not take every lookup down for a while.
        val r = FakeResolver { _, wire -> answerTo(wire) }.apply { status = 400 }
        val c = client(r)
        // Answered with a failure for this one name, never null: null means "the resolver cannot be reached".
        val refused = c.resolve(query("bad.example"))
        assertNotNull(refused)
        assertEquals(DnsPacket.RCODE_SERVFAIL, refused!![3].toInt() and 0x0F)
        assertEquals(1, r.requests.size)
        r.status = 200
        assertNotNull(c.resolve(query("good.example")))
    }

    @Test fun aChunkedAnswerAndAClosingConnectionAreUnderstood() {
        val r = FakeResolver { _, wire -> answerTo(wire) }.apply {
            chunked = true
            closeAfterEach = true
        }
        val c = client(r)
        assertEquals(1, DnsPacket.addresses(c.resolve(query("a.example"))!!).size)
        assertEquals(1, DnsPacket.addresses(c.resolve(query("b.example"))!!).size)
        // "Connection: close" was honoured: each lookup had its own connection.
        assertEquals(2, r.dials.size)
        assertTrue(r.open.all { it.closed })
    }

    @Test fun somethingThatIsNotALookupIsNotSent() {
        val r = FakeResolver { _, wire -> answerTo(wire) }
        assertNull(client(r).resolve(byteArrayOf(1, 2, 3)))
        assertTrue(r.dials.isEmpty())
    }
}
