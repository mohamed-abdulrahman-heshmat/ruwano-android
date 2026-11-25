package com.ruwano.launcher.core

/**
 * Apps where adult content is shared in channels, groups, bots and feeds that no filter can see inside: the pictures
 * come from the app's own servers, often over connections that never ask the phone's DNS (Telegram connects to
 * fixed addresses). The only way to close them is to close the app, and the sites they are reached from in a browser.
 *
 * Both lists are exact and short on purpose: a package or a site is here only when the service is one of these.
 * An unofficial client with another package name is not covered; add it here when it is found.
 */
object SharingApps {
    val packages: Set<String> = setOf(
        // Telegram and its common clients.
        "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.messenger.beta", "org.thunderdog.challegram",
        "org.telegram.plus", "nekox.messenger", "tw.nekomimi.nekogram", "com.exteragram.messenger", "it.owlgram.android",
        "uz.unnarsx.cherrygram",
        // Discord.
        "com.discord",
        // Reddit and its common clients.
        "com.reddit.frontpage", "com.rubenmayayo.reddit", "com.laurencedawson.reddit_sync", "free.reddit.news",
        "com.andrewshu.android.reddit", "o.o.joey",
        // X (Twitter), Tumblr, Snapchat.
        "com.twitter.android", "com.twitter.android.lite", "com.tumblr", "com.snapchat.android",
    )

    /** Sites of the same services, with the servers their pictures and videos come from. Matches subdomains. */
    private val domains: Set<String> = setOf(
        "telegram.org", "telegram.me", "telegram.dog", "t.me", "telegra.ph", "telesco.pe", "cdn-telegram.org",
        "discord.com", "discord.gg", "discord.gift", "discord.media", "discordapp.com", "discordapp.net", "discordcdn.com",
        "reddit.com", "redd.it", "redditmedia.com", "redditstatic.com", "reddituploads.com",
        "x.com", "twitter.com", "twimg.com", "t.co",
        "tumblr.com",
        "snapchat.com", "snap.com", "sc-cdn.net",
    )

    fun closes(name: String): Boolean {
        val host = SiteList.normalize(name)
        if (host.isEmpty()) return false
        return SiteList.suffixes(host).any { it in domains }
    }
}

/**
 * AI made for sexual chat and pictures: companion and role-play chat, and picture makers widely used for explicit
 * images. General assistants (ChatGPT, Gemini, Claude...) are not in it (owner decision, 0.6.6).
 */
object AiSites {
    val domains: List<String> = listOf(
        "character.ai", "c.ai", "janitorai.com", "crushon.ai", "candy.ai", "replika.com", "replika.ai",
        "chai-research.com", "spicychat.ai", "perchance.org", "civitai.com", "pixai.art", "tensor.art",
        "seaart.ai", "novelai.net", "promptchan.ai",
    )
    private val set = domains.toSet()

    fun closes(name: String): Boolean {
        val host = SiteList.normalize(name)
        if (host.isEmpty()) return false
        return SiteList.suffixes(host).any { it in set }
    }
}
