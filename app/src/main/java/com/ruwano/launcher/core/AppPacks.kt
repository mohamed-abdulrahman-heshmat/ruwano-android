package com.ruwano.launcher.core

/**
 * Quick picks for the guardian's Approved apps (benchmark, 2026-12-14: Opal approves whole groups at once, and the
 * usability findings P6 to P8 ask for a setup that ends clearly). A pack only proposes apps; the guardian sees their
 * names and approves them in one step, and can untick any of them afterwards.
 *
 * Packs never hold an app that no filter can see inside ([SharingApps]): those stay a choice made one by one.
 */
object AppPacks {
    enum class Pack { Calls, Study, Money }

    /** Messaging apps most families use for calls and school groups, besides the phone's own dialer and messages. */
    private val messaging = setOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging")

    /** Classes, homework, documents, translation and maths. */
    private val study = setOf(
        "com.google.android.apps.classroom", "com.google.android.apps.docs", "com.google.android.apps.docs.editors.docs",
        "com.google.android.apps.docs.editors.sheets", "com.google.android.apps.docs.editors.slides",
        "com.google.android.keep", "com.google.android.apps.translate", "com.google.android.calculator",
        "com.microsoft.teams", "com.microsoft.office.word", "com.microsoft.office.excel", "com.microsoft.office.powerpoint",
        "com.microsoft.office.officehubrow", "com.microsoft.office.onenote", "us.zoom.videomeetings",
        "org.khanacademy.android", "com.duolingo", "com.quizlet.quizletandroid", "com.microblink.photomath",
        "com.google.android.apps.education.bloom",
    )

    /**
     * Banks and wallets have no common Android category and their package names differ from bank to bank, so they are
     * found by words in the app's name. The guardian sees each name before approving.
     */
    private val moneyWords = listOf("bank", "banque", "wallet", "pay", "cash", "fawry", "cib", "nbe", "qnb", "hsbc")

    /** Arabic words are found inside a word too: "البنك" holds "بنك". */
    private val moneyWordsArabic = listOf("بنك", "مصرف", "محفظه", "فوري", "كاش", "باي")

    /**
     * The apps of [pack] among [apps]. [roles] holds the packages that answer the phone's own roles (dialer, messages,
     * contacts, clock) on this phone, read by the caller; they belong to Calls.
     */
    fun members(pack: Pack, apps: List<AppInfo>, roles: Set<String> = emptySet()): List<AppInfo> =
        apps.filter { app -> app.packageName !in SharingApps.packages && belongs(pack, app, roles) }

    private fun belongs(pack: Pack, app: AppInfo, roles: Set<String>): Boolean = when (pack) {
        Pack.Calls -> app.packageName in roles || app.packageName in messaging
        Pack.Study -> app.packageName in study
        Pack.Money -> {
            val label = ArabicSearch.normalize(app.label.lowercase())
            // A Latin word starts a word of the name: "PayPal" and "Google Pay", but not "Display".
            val words = label.split(Regex("[^\\p{L}\\p{N}]+"))
            words.any { w -> moneyWords.any { w.startsWith(it) } || w.endsWith("pay") } ||
                moneyWordsArabic.any { label.contains(ArabicSearch.normalize(it)) }
        }
    }
}
