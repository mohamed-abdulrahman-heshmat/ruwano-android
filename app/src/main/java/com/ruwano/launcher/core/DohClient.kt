package com.ruwano.launcher.core

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** One open, encrypted connection to the resolver. */
interface DohConnection : Closeable {
    val input: InputStream
    val output: OutputStream

    /** The longest a read may wait from now on. */
    fun readTimeout(ms: Int)
}

/** Opens a connection to the resolver at [address] (an IP address, so no name lookup is needed to reach it). */
fun interface DohDialer {
    @Throws(IOException::class)
    fun open(address: String, timeoutMs: Int): DohConnection
}

/**
 * DNS over HTTPS (RFC 8484, POST, HTTP/1.1) to the filtering resolver. Lookups leave the phone encrypted,
 * to the same resolver as before, so what is filtered does not change.
 *
 * - The resolver is reached by its IP addresses; the certificate is checked for its name by the [DohDialer].
 *   No plain lookup is ever made, not even to find the resolver.
 * - There is no fallback to plain DNS. When no address answers, [resolve] returns null and the caller
 *   answers SERVFAIL: a failure is visible instead of quietly unencrypted.
 * - It never hangs: one lookup is given [TOTAL_MS] in all, and an address that just failed is not tried
 *   again for [RETRY_AFTER_MS], so lookups fail fast while the network is down.
 * - The address that answered last is asked first, so a network that cannot reach some addresses does not
 *   pay for them again every time their rest ends.
 * - Connections are kept open and reused, and answers are remembered in memory for as long as the resolver
 *   allows (at most [MAX_TTL_S]), because a new encrypted connection costs several round trips.
 *
 * [onReach] is told whether the resolver answered, only after it was really asked: a remembered answer says nothing about
 * the network of now, and neither does a lookup that began before [networkChanged] or [close].
 *
 * Nothing is logged or stored. Pure Java networking types only, so it is unit-tested with a fake resolver.
 */
class DohClient(
    private val dialer: DohDialer,
    private val addresses: List<String>,
    private val host: String,
    private val onReach: (Boolean) -> Unit = {},
    private val elapsedMs: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private class Live(val conn: DohConnection, val address: String, val era: Int, var lastUsedMs: Long) {
        val input = BufferedInputStream(conn.input, 4096)
    }

    private class Cached(val answer: ByteArray, val untilMs: Long)

    private val lock = Any()
    private val idle = ArrayDeque<Live>()
    private val failedAt = HashMap<String, Long>()

    /** Counts the networks: what a lookup of an earlier one learned about the addresses is not kept. */
    private var era = 0

    @Volatile private var lastGood: String? = null
    private val cache = object : LinkedHashMap<String, Cached>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Cached>?): Boolean = size > MAX_CACHED
    }

    /**
     * The resolver's answer to [query] with the query's own id, or null when it could not be asked. [fresh]: really asks,
     * past the remembered answers and the addresses that rest, to learn whether the resolver answers now.
     */
    fun resolve(query: ByteArray, fresh: Boolean = false): ByteArray? {
        val q = DnsPacket.parseQuestion(query) ?: return null
        val key = "${q.name.lowercase()}|${q.type}|${q.qclass}"
        val now = elapsedMs()
        if (!fresh) synchronized(lock) { cache[key]?.takeIf { it.untilMs > now }?.answer }?.let { return withId(it, query) }
        val deadline = now + TOTAL_MS
        // RFC 8484: the id on the wire is 0; the caller's id is put back into the answer.
        val wire = query.copyOf().also {
            it[0] = 0
            it[1] = 0
        }
        val asOf = synchronized(lock) { era }
        var asked = false
        val good = lastGood
        val order = if (good == null) addresses else listOf(good) + (addresses - good)
        for (address in order) {
            if (!fresh && synchronized(lock) { failedAt[address]?.let { elapsedMs() - it < RETRY_AFTER_MS } == true }) continue
            asked = true
            val answer = try {
                ask(address, wire, deadline, asOf)
            } catch (expected: QueryRejected) {
                // The resolver refused this one query (4xx): the address is fine and another would refuse it too. An
                // answer, not null: null reads as "resolver unreachable" and the filter showed as not working
                // (council review).
                report(asOf, true)
                return DnsPacket.refuse(query, q, DnsPacket.RCODE_SERVFAIL)
            }
            if (answer != null) {
                remember(key, answer)
                report(asOf, true)
                return withId(answer, query)
            }
            if (elapsedMs() >= deadline) break
        }
        if (asked) report(asOf, false)
        return null
    }

    private fun report(asOf: Int, reached: Boolean) {
        if (synchronized(lock) { asOf == era }) onReach(reached)
    }

    /** The resolver answered this query with a 4xx: the query was at fault, not the address. */
    private class QueryRejected(status: Int) : IOException("resolver refused the query: $status")

    /** One address: an open connection first; if that one turns out to be dead, once more on a new one. */
    private fun ask(address: String, wire: ByteArray, deadline: Long, asOf: Int): ByteArray? {
        // A dead reused connection (the network changed) spends part of the time; a new one that then runs out of time
        // says nothing about the address, so it does not rest.
        var reusedFailed = false
        take(address)?.let { live ->
            try {
                return exchange(live, wire, deadline)
            } catch (rejected: QueryRejected) {
                throw rejected
            } catch (expected: IOException) {
                // The resolver closed a connection that sat unused: normal, a new one is opened below.
                drop(live)
                reusedFailed = true
            }
        }
        val left = (deadline - elapsedMs()).toInt()
        if (left <= 0) return null
        var live: Live? = null
        return try {
            live = Live(dialer.open(address, minOf(CONNECT_MS, left)), address, asOf, elapsedMs())
            exchange(live, wire, deadline)
        } catch (rejected: QueryRejected) {
            throw rejected
        } catch (expected: IOException) {
            // Unreachable, refused, timed out or a bad answer: this address rests, the next one is tried.
            live?.let { drop(it) }
            if (!reusedFailed) synchronized(lock) { if (asOf == era) failedAt[address] = elapsedMs() }
            null
        }
    }

    private fun exchange(live: Live, wire: ByteArray, deadline: Long): ByteArray {
        val left = (deadline - elapsedMs()).toInt()
        if (left <= 0) throw IOException("out of time")
        live.conn.readTimeout(minOf(READ_MS, left))
        val head = "POST $PATH HTTP/1.1\r\nHost: $host\r\nContent-Type: $MEDIA\r\nAccept: $MEDIA\r\nContent-Length: ${wire.size}\r\n\r\n"
        live.conn.output.write(head.toByteArray(Charsets.US_ASCII) + wire)
        live.conn.output.flush()
        val response = DohHttp.read(live.input)
        if (response.status != HTTP_OK || response.body.size < DNS_HEADER) {
            drop(live)
            // 400, 413 and 415 are about this query, not the address: they must not make the address rest. Other
            // 4xx (403, 429 rate limit) are about the address or client: it rests and the next one is tried.
            throw if (response.status in HTTP_CLIENT_ERRORS) QueryRejected(response.status) else IOException("resolver answered ${response.status}")
        }
        synchronized(lock) {
            if (live.era == era) {
                failedAt.remove(live.address)
                lastGood = live.address
            }
        }
        if (response.keepAlive) give(live) else drop(live)
        return response.body
    }

    private fun take(address: String): Live? = synchronized(lock) {
        val now = elapsedMs()
        val stale = idle.filter { now - it.lastUsedMs > IDLE_MS }
        idle.removeAll(stale)
        stale.forEach { close(it) }
        idle.lastOrNull { it.address == address }?.also { idle.remove(it) }
    }

    private fun give(live: Live) {
        live.lastUsedMs = elapsedMs()
        val extra = synchronized(lock) {
            // A lookup that ends after close() does not fill the pool again (audit R18), nor one of an earlier network.
            if (closed || live.era != era) return@synchronized live
            idle.addLast(live)
            if (idle.size > MAX_IDLE) idle.removeFirst() else null
        }
        extra?.let { close(it) }
    }

    private fun drop(live: Live) {
        synchronized(lock) { idle.remove(live) }
        close(live)
    }

    private fun close(live: Live) {
        try {
            live.conn.close()
        } catch (expected: IOException) {
            // Already closed by the other side.
        } catch (expected: RuntimeException) {
            // A connection that fails to close is thrown away all the same; it must never end the app.
        }
    }

    private fun remember(key: String, answer: ByteArray) {
        val rcode = DnsPacket.rcode(answer)
        if (rcode != 0 && rcode != DnsPacket.RCODE_NXDOMAIN) return
        val ttl = DnsPacket.minAnswerTtl(answer) ?: NEGATIVE_TTL_S
        if (ttl <= 0) return
        val until = elapsedMs() + minOf(ttl, MAX_TTL_S) * 1000
        synchronized(lock) { cache[key] = Cached(answer, until) }
    }

    private fun withId(answer: ByteArray, query: ByteArray): ByteArray = answer.copyOf().also {
        it[0] = query[0]
        it[1] = query[1]
    }

    private var closed = false

    /** Lets connections be kept again after [close] (the filter started again in the same service). */
    fun reopen() {
        synchronized(lock) { closed = false }
    }

    /**
     * The phone moved to another network (Wi-Fi to mobile data): the open connections belong to the old one and every
     * address gets a fresh try. Remembered answers stay; they do not depend on the network.
     */
    fun networkChanged() {
        val open = synchronized(lock) {
            era++
            failedAt.clear()
            lastGood = null
            idle.toList().also { idle.clear() }
        }
        open.forEach { close(it) }
    }

    /** Closes the open connections and forgets the remembered answers. */
    fun close() {
        val open = synchronized(lock) {
            closed = true
            era++
            cache.clear()
            failedAt.clear()
            idle.toList().also { idle.clear() }
        }
        open.forEach { close(it) }
    }

    companion object {
        const val PATH = "/dns-query"
        const val MEDIA = "application/dns-message"
        const val TOTAL_MS = 5000L
        const val CONNECT_MS = 2500
        const val READ_MS = 2500
        const val RETRY_AFTER_MS = 15_000L
        const val MAX_TTL_S = 300L
        private const val NEGATIVE_TTL_S = 30L
        private const val IDLE_MS = 25_000L

        /** As many as the filter's lookup threads, so a burst of lookups reuses open connections. */
        private const val MAX_IDLE = 8
        private const val MAX_CACHED = 300
        private const val HTTP_OK = 200
        private val HTTP_CLIENT_ERRORS = setOf(400, 413, 415)
        private const val DNS_HEADER = 12
    }
}

/** The little of HTTP/1.1 that a DNS-over-HTTPS answer needs. */
internal object DohHttp {
    class Response(val status: Int, val body: ByteArray, val keepAlive: Boolean)

    private const val MAX_HEAD = 8192
    private const val MAX_BODY = 65_535

    private fun bad(why: String): Nothing = throw IOException(why)

    fun read(input: InputStream): Response {
        val statusLine = line(input)
        val parts = statusLine.split(' ')
        if (parts.size < 2 || !parts[0].startsWith("HTTP/1.")) bad("not an HTTP answer")
        val status = parts[1].toIntOrNull() ?: bad("not an HTTP answer")
        var length = -1
        var chunked = false
        var keepAlive = parts[0] == "HTTP/1.1"
        var headBytes = statusLine.length
        while (true) {
            val h = line(input)
            if (h.isEmpty()) break
            headBytes += h.length
            if (headBytes > MAX_HEAD) bad("answer head too long")
            val name = h.substringBefore(':').trim().lowercase()
            val value = h.substringAfter(':', "").trim().lowercase()
            when (name) {
                "content-length" -> length = value.toIntOrNull() ?: bad("bad length")
                "transfer-encoding" -> chunked = value.contains("chunked")
                "connection" -> keepAlive = !value.contains("close") && (keepAlive || value.contains("keep-alive"))
            }
        }
        val body = when {
            chunked -> chunks(input)
            length in 0..MAX_BODY -> exactly(input, length)
            else -> bad("answer without a usable length")
        }
        return Response(status, body, keepAlive)
    }

    private fun chunks(input: InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        while (true) {
            val size = line(input).substringBefore(';').trim().toIntOrNull(16) ?: bad("bad chunk")
            if (size == 0) {
                // Trailers, if any, end with an empty line.
                while (line(input).isNotEmpty()) Unit
                return out.toByteArray()
            }
            // Subtracted, not added: a huge size wrapped the sum past MAX_BODY and allocated ~2 GB (council review, 2026-12-15).
            if (size < 0 || size > MAX_BODY - out.size()) bad("answer too long")
            out.write(exactly(input, size))
            if (line(input).isNotEmpty()) bad("bad chunk end")
        }
    }

    private fun exactly(input: InputStream, n: Int): ByteArray {
        val out = ByteArray(n)
        var got = 0
        while (got < n) {
            val r = input.read(out, got, n - got)
            if (r < 0) bad("connection closed")
            got += r
        }
        return out
    }

    /** One line without its line end. */
    private fun line(input: InputStream): String {
        val sb = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0) bad("connection closed")
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            if (sb.length >= MAX_HEAD) bad("line too long")
            sb.append(c.toChar())
        }
    }
}
