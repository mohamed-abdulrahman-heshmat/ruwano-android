package com.ruwano.launcher.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream

class DnsTlsFramingTest {
    @Test fun frameUsesTwoByteBigEndianLengthPrefix() {
        val message = byteArrayOf(1, 2, 3)
        assertArrayEquals(byteArrayOf(0, 3, 1, 2, 3), DnsTlsFraming.frame(message))
    }

    @Test fun readFrameReturnsTheWholeDnsMessage() {
        val framed = byteArrayOf(0, 4, 10, 20, 30, 40)
        assertArrayEquals(byteArrayOf(10, 20, 30, 40), DnsTlsFraming.readFrame(ByteArrayInputStream(framed)))
    }

    @Test fun readFrameRejectsTruncatedOrOversizedMessages() {
        assertNull(DnsTlsFraming.readFrame(ByteArrayInputStream(byteArrayOf(0, 4, 1, 2))))
        assertNull(DnsTlsFraming.readFrame(ByteArrayInputStream(byteArrayOf(0, 5, 1, 2, 3, 4, 5)), maxBytes = 4))
    }
}
