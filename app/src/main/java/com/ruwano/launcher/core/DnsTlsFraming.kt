package com.ruwano.launcher.core

import java.io.InputStream

/** Length-prefix framing for DNS-over-TLS messages (RFC 7858). */
object DnsTlsFraming {
    const val MAX_DNS_MESSAGE_BYTES = 4096

    fun frame(message: ByteArray): ByteArray {
        require(message.isNotEmpty()) { "DNS message cannot be empty" }
        require(message.size <= 0xFFFF) { "DNS message exceeds the two-byte frame length" }
        return byteArrayOf((message.size ushr 8).toByte(), message.size.toByte()) + message
    }

    /** Read one complete frame; return null for EOF, truncation, zero-length or oversized messages. */
    fun readFrame(input: InputStream, maxBytes: Int = MAX_DNS_MESSAGE_BYTES): ByteArray? {
        require(maxBytes in 1..0xFFFF) { "Invalid maximum DNS message size" }
        val high = input.read()
        if (high < 0) return null
        val low = input.read()
        if (low < 0) return null
        val size = (high shl 8) or low
        if (size == 0 || size > maxBytes) return null

        val message = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val count = input.read(message, offset, size - offset)
            if (count < 0) return null
            if (count == 0) {
                val next = input.read()
                if (next < 0) return null
                message[offset++] = next.toByte()
            } else {
                offset += count
            }
        }
        return message
    }
}
