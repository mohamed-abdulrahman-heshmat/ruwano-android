package com.ruwano.launcher.core

/** A UDP datagram inside an IPv4 packet. Offsets are into the original packet array. */
class UdpPacket(
    val srcIp: ByteArray,
    val dstIp: ByteArray,
    val srcPort: Int,
    val dstPort: Int,
    val payloadOffset: Int,
    val payloadLength: Int,
)

/** IPv4 + UDP framing for the DNS tunnel. No Android types. */
object IpUdp {
    private fun u16(p: ByteArray, i: Int) = ((p[i].toInt() and 0xFF) shl 8) or (p[i + 1].toInt() and 0xFF)

    /** Parses an unfragmented IPv4 UDP packet; anything else returns null. */
    fun parse(p: ByteArray, len: Int): UdpPacket? {
        if (len < 28 || len > p.size) return null
        if ((p[0].toInt() shr 4) != 4) return null
        val ihl = (p[0].toInt() and 0x0F) * 4
        if (ihl < 20 || len < ihl + 8) return null
        if ((p[9].toInt() and 0xFF) != 17) return null // UDP
        if (u16(p, 6) and 0x3FFF != 0) return null // fragment
        val udpLen = u16(p, ihl + 4)
        if (udpLen < 8 || ihl + udpLen > len) return null
        return UdpPacket(
            srcIp = p.copyOfRange(12, 16),
            dstIp = p.copyOfRange(16, 20),
            srcPort = u16(p, ihl),
            dstPort = u16(p, ihl + 2),
            payloadOffset = ihl + 8,
            payloadLength = udpLen - 8,
        )
    }

    /** A UDP reply to [request]: addresses and ports swapped, [payload] as data, IP checksum valid. */
    fun reply(request: UdpPacket, payload: ByteArray): ByteArray {
        val total = 20 + 8 + payload.size
        val out = ByteArray(total)
        out[0] = 0x45
        out[2] = (total shr 8).toByte()
        out[3] = total.toByte()
        out[6] = 0x40 // don't fragment
        out[8] = 64 // ttl
        out[9] = 17
        System.arraycopy(request.dstIp, 0, out, 12, 4) // source = what was the destination
        System.arraycopy(request.srcIp, 0, out, 16, 4)
        val sum = checksum(out, 0, 20)
        out[10] = (sum shr 8).toByte()
        out[11] = sum.toByte()
        out[20] = (request.dstPort shr 8).toByte()
        out[21] = request.dstPort.toByte()
        out[22] = (request.srcPort shr 8).toByte()
        out[23] = request.srcPort.toByte()
        val udpLen = 8 + payload.size
        out[24] = (udpLen shr 8).toByte()
        out[25] = udpLen.toByte()
        // UDP checksum 0 means "none", which is valid over IPv4.
        System.arraycopy(payload, 0, out, 28, payload.size)
        return out
    }

    fun checksum(b: ByteArray, off: Int, len: Int): Int {
        var sum = 0L
        var i = off
        while (i + 1 < off + len) {
            sum += u16(b, i)
            i += 2
        }
        if (len % 2 == 1) sum += (b[off + len - 1].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }
}
