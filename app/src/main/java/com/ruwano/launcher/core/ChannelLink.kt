package com.ruwano.launcher.core

/**
 * Ruwano's channel on WhatsApp, outside the app (owner, 2026-12-24): posts, and the dates of the 3-month groups. A group's
 * own link is given on the channel, never here. Pure, so it is unit-tested.
 *
 * When the channel exists, put its link in [LINK]. While it is empty, or is not a channel's link, the row in Settings says
 * that the channel is not open yet.
 */
object ChannelLink {
    const val LINK = ""

    private val PLACES = listOf("https://whatsapp.com/channel/", "https://www.whatsapp.com/channel/")

    /** The address WhatsApp opens for [link], or null when there is nothing to open. */
    fun address(link: String = LINK): String? = link.trim().takeIf { text -> PLACES.any { text.startsWith(it) && text.length > it.length } }
}
