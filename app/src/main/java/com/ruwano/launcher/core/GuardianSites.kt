package com.ruwano.launcher.core

/**
 * Apps whose own sites the website filter closes in Guardian mode ([DnsRules]), approved or not (the owner's list, 0.6.6).
 * Such an app opens and stays empty where the filter works in it, so the approved-apps list says it before the guardian
 * approves it. Telegram is not here: it connects to fixed addresses, which no name filter sees.
 */
object GuardianSites {
    private val sites = mapOf(
        "com.pinterest" to "pinterest.com",
        "com.pinterest.twa" to "pinterest.com",
        "com.imgur.mobile" to "imgur.com",
        "com.tumblr" to "tumblr.com",
        "com.twitter.android" to "x.com",
        "com.twitter.android.lite" to "x.com",
        "com.reddit.frontpage" to "reddit.com",
        "com.discord" to "discord.com",
        "com.snapchat.android" to "snapchat.com",
    )

    /** True when [pkg] would open without its content: the filter is on, works in it, and closes its site. */
    fun closedFor(pkg: String, prefs: AppPrefs): Boolean {
        val site = sites[pkg] ?: return false
        val filtered = prefs.filterApps?.contains(pkg) ?: true
        return prefs.dnsEnabled && filtered && DnsRules.closedInGuardian(site)
    }
}
