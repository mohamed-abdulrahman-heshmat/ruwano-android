package com.ruwano.launcher.core

data class DnsQuestion(val name: String, val type: Int, val qclass: Int, val end: Int)

/** An address record taken from an upstream answer. [data] is 4 bytes (A) or 16 bytes (AAAA). */
class DnsAddress(val type: Int, val ttl: Long, val data: ByteArray)

/**
 * Minimal DNS wire handling for the on-device filter: read one question, answer locally with a refusal or
 * with address records. No Android types, so it is unit-tested.
 */
object DnsPacket {
    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    const val RCODE_SERVFAIL = 2
    const val RCODE_NXDOMAIN = 3
    const val MAX_LABEL = 63

    private fun u16(p: ByteArray, i: Int) = ((p[i].toInt() and 0xFF) shl 8) or (p[i + 1].toInt() and 0xFF)
    private fun u32(p: ByteArray, i: Int) = (u16(p, i).toLong() shl 16) or u16(p, i + 2).toLong()

    /** The single question of a standard query, or null for anything else (responses, odd packets). */
    fun parseQuestion(p: ByteArray, len: Int = p.size): DnsQuestion? {
        if (len < 17 || len > p.size) return null
        if (u16(p, 2) and 0x8000 != 0) return null
        if (u16(p, 4) != 1) return null
        var i = 12
        val name = StringBuilder()
        while (true) {
            if (i >= len) return null
            val l = p[i].toInt() and 0xFF
            if (l == 0) {
                i++
                break
            }
            if (l and 0xC0 != 0 || i + 1 + l > len) return null
            if (name.isNotEmpty()) name.append('.')
            for (k in 0 until l) {
                val b = p[i + 1 + k].toInt() and 0xFF
                // A dot inside a label, or a byte past ASCII, reads like another name ("bank.com" as one label):
                // its answer would be cached for the real name (council review, 2026-12-15). Real names never have them.
                if (b == 0x2E || b >= 0x80) return null
                name.append(b.toChar().lowercaseChar())
            }
            i += 1 + l
        }
        if (i + 4 > len) return null
        return DnsQuestion(name.toString(), u16(p, i), u16(p, i + 2), i + 4)
    }

    /** Header plus the original question, flagged as a response with [rcode] and no answers. */
    fun refuse(query: ByteArray, q: DnsQuestion, rcode: Int): ByteArray {
        val out = query.copyOfRange(0, q.end)
        setResponseHeader(out, rcode, answers = 0)
        return out
    }

    /** Header plus the original question and [addresses] as answers whose owner name points at the question. */
    fun answer(query: ByteArray, q: DnsQuestion, addresses: List<DnsAddress>): ByteArray {
        val body = java.io.ByteArrayOutputStream()
        body.write(query, 0, q.end)
        for (a in addresses) {
            body.write(0xC0)
            body.write(0x0C)
            body.write(a.type shr 8)
            body.write(a.type and 0xFF)
            body.write(0)
            body.write(1)
            val ttl = a.ttl.coerceIn(0, 0x7FFFFFFF)
            body.write((ttl shr 24).toInt() and 0xFF)
            body.write((ttl shr 16).toInt() and 0xFF)
            body.write((ttl shr 8).toInt() and 0xFF)
            body.write(ttl.toInt() and 0xFF)
            body.write(a.data.size shr 8)
            body.write(a.data.size and 0xFF)
            body.write(a.data)
        }
        val out = body.toByteArray()
        setResponseHeader(out, rcode = 0, answers = addresses.size)
        return out
    }

    private fun setResponseHeader(p: ByteArray, rcode: Int, answers: Int) {
        val rd = p[2].toInt() and 0x01
        p[2] = (0x80 or rd).toByte() // QR=1, opcode 0, RD copied
        p[3] = (0x80 or (rcode and 0x0F)).toByte() // RA=1
        p[4] = 0
        p[5] = 1 // QDCOUNT = 1
        p[6] = (answers shr 8).toByte()
        p[7] = answers.toByte()
        p[8] = 0
        p[9] = 0
        p[10] = 0
        p[11] = 0
    }

    /** A recursive query for [name] of [type] with the given id. */
    fun query(id: Int, name: String, type: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        out.write(id shr 8)
        out.write(id and 0xFF)
        out.write(0x01) // RD
        out.write(0x00)
        out.write(byteArrayOf(0, 1, 0, 0, 0, 0, 0, 0))
        for (l in name.split('.').filter { it.isNotEmpty() }) {
            val b = l.toByteArray(Charsets.US_ASCII)
            // A DNS label is 1 to 63 bytes: a longer one wrote its length into the two flag bits of the next byte.
            require(b.size <= MAX_LABEL) { "DNS label too long" }
            out.write(b.size)
            out.write(b)
        }
        out.write(0)
        out.write(type shr 8)
        out.write(type and 0xFF)
        out.write(0)
        out.write(1)
        return out.toByteArray()
    }

    fun id(p: ByteArray): Int = u16(p, 0)

    fun rcode(p: ByteArray): Int = p[3].toInt() and 0x0F

    /** All A and AAAA answers of a response. Names are skipped, never decoded. */
    fun addresses(p: ByteArray, len: Int = p.size): List<DnsAddress> {
        if (len < 12 || len > p.size) return emptyList()
        val qd = u16(p, 4)
        val an = u16(p, 6)
        var i = 12
        repeat(qd) {
            i = skipName(p, i, len)
            if (i < 0) return emptyList()
            i += 4
        }
        val out = ArrayList<DnsAddress>()
        repeat(an) {
            i = skipName(p, i, len)
            if (i < 0 || i + 10 > len) return out
            val type = u16(p, i)
            val ttl = u32(p, i + 4)
            val rdLen = u16(p, i + 8)
            i += 10
            if (i + rdLen > len) return out
            if ((type == TYPE_A && rdLen == 4) || (type == TYPE_AAAA && rdLen == 16)) {
                out.add(DnsAddress(type, ttl, p.copyOfRange(i, i + rdLen)))
            }
            i += rdLen
        }
        return out
    }

    /** The shortest time to live (seconds) among the answer records, or null when there is none or it cannot be read. */
    fun minAnswerTtl(p: ByteArray, len: Int = p.size): Long? {
        if (len < 12 || len > p.size) return null
        var i = 12
        repeat(u16(p, 4)) {
            i = skipName(p, i, len)
            if (i < 0) return null
            i += 4
        }
        var min: Long? = null
        repeat(u16(p, 6)) {
            i = skipName(p, i, len)
            if (i < 0 || i + 10 > len) return null
            val ttl = u32(p, i + 4)
            i += 10 + u16(p, i + 8)
            if (i > len) return null
            min = minOf(min ?: ttl, ttl)
        }
        return min
    }

    /**
     * A copy of [p] with every answer and authority record's time to live at most [maxSeconds]. A change of rules (Guardian
     * mode, a closed list switched on) then reaches the phone's and the apps' caches within minutes, not after the hours
     * a resolver may give. A packet that cannot be read is returned as it is.
     */
    fun capTtl(p: ByteArray, maxSeconds: Long, len: Int = p.size): ByteArray {
        if (len < 12 || len > p.size) return p
        val out = p.copyOf(len)
        var i = 12
        repeat(u16(p, 4)) {
            i = skipName(p, i, len)
            if (i < 0) return p
            i += 4
        }
        val records = u16(p, 6) + u16(p, 8)
        repeat(records) {
            i = skipName(p, i, len)
            if (i < 0 || i + 10 > len) return p
            if (u32(p, i + 4) > maxSeconds) {
                out[i + 4] = (maxSeconds ushr 24).toByte()
                out[i + 5] = (maxSeconds ushr 16).toByte()
                out[i + 6] = (maxSeconds ushr 8).toByte()
                out[i + 7] = maxSeconds.toByte()
            }
            i += 10 + u16(p, i + 8)
            if (i > len) return p
        }
        return out
    }

    /** Index just after the name that starts at [start], or -1 when malformed. */
    private fun skipName(p: ByteArray, start: Int, len: Int): Int {
        var i = start
        while (true) {
            if (i >= len) return -1
            val l = p[i].toInt() and 0xFF
            when {
                l == 0 -> return i + 1
                l and 0xC0 == 0xC0 -> return if (i + 2 <= len) i + 2 else -1
                l and 0xC0 != 0 -> return -1
                else -> i += 1 + l
            }
        }
    }
}
