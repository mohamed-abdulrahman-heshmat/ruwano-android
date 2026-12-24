package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelLinkTest {
    @Test fun aChannelLinkIsKept() = assertEquals("https://whatsapp.com/channel/abc", ChannelLink.address(" https://whatsapp.com/channel/abc "))

    /** A group's link too: it is given on the channel, to who asks to join. */
    @Test fun anythingElseOpensNothing() {
        listOf("", " ", "https://whatsapp.com/channel/", "http://whatsapp.com/channel/abc", "https://chat.whatsapp.com/abc", "https://example.com/abc")
            .forEach { assertNull(it, ChannelLink.address(it)) }
    }

    /** What ships is either empty or something that opens: a mistyped link must not pass for no link. */
    @Test fun theLinkInTheAppIsEmptyOrRight() = assertTrue(ChannelLink.LINK.isEmpty() || ChannelLink.address() != null)
}
