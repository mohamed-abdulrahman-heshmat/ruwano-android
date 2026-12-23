package com.ruwano.launcher.core

import kotlin.math.max
import kotlin.math.roundToInt

enum class CoverStyle { Pixelate, Blur, Black, Gray }

/** Which kind of found area gets a cover. */
enum class CoverWho { Both, Faces, People }

/** Whose pictures get a cover. Judged on the phone, faces by a small model, bodies by a larger one; see [PeopleJudge]. */
enum class CoverGender { All, Women, Men }

/** How easily an area counts as a person. The number is the strictness of [CoverRules.keep]: lower covers more. */
enum class CoverSensitivity(val strictness: Int) { Highest(30), High(40), Low(50) }

/** The person's choices for "Cover people on screen". Pure, so it is unit-tested. */
data class CoverSettings(
    val style: CoverStyle = CoverStyle.Pixelate,
    /** 1 (light) to 10 (heavy). Used by Pixelate and Blur. */
    val strength: Int = DEFAULT_STRENGTH,
    val sensitivity: CoverSensitivity = CoverSensitivity.High,
    val who: CoverWho = CoverWho.Both,
    /** Pixelate and Blur without colors. */
    val gray: Boolean = false,
    val gender: CoverGender = CoverGender.All,
    /** Explicit pictures are covered whatever [gender] and [who] say. */
    val adult: Boolean = true,
    /**
     * The apps the cover works in (package names; [CoverPlaces]). The person chooses them before the cover first
     * starts. Empty only before that, or when every chosen app was removed: the cover then works in every app.
     */
    val apps: Set<String> = emptySet(),
    /** A notice when one of [apps] opens while the cover is off. */
    val remind: Boolean = true,
) {
    /**
     * Size of one pixel block (Pixelate) or of the smoothing step (Blur) for a cover that is [w] x [h]
     * capture pixels. Strength 5 gives the block size Ruwano used before the setting existed.
     */
    fun block(w: Int, h: Int): Int = max(2, (max(w, h) * (0.02f + 0.02f * strength.coerceIn(1, 10))).roundToInt())

    /**
     * C-02: true when [next] covers less than this. A lower sensitivity or strength, fewer kinds of area or people,
     * explicit pictures or the reminder off, or an app taken off the chosen list. Style and colors are looks only
     * (matrix 3.3). No chosen apps means every app, so emptying the list covers more, and the first choice of apps
     * (from none) is setup, not a loosening.
     */
    fun loosenedBy(next: CoverSettings): Boolean =
        (apps.isNotEmpty() && next.apps.isNotEmpty() && !next.apps.containsAll(apps)) ||
            next.sensitivity.strictness > sensitivity.strictness ||
            next.strength < strength ||
            !kinds(next.who).containsAll(kinds(who)) ||
            !genders(next.gender).containsAll(genders(gender)) ||
            (adult && !next.adult) ||
            (remind && !next.remind)

    fun encode(): String =
        listOf(style.name, strength, sensitivity.name, who.name, gray, gender.name, adult, CHOSEN, apps.sorted().joinToString(APPS), remind)
            .joinToString(",")

    companion object {
        const val DEFAULT_STRENGTH = 5

        /** Between package names in [encode]; a package name has letters, digits, "_" and "." only. */
        private const val APPS = "|"

        /**
         * The eighth part. Test builds of 0.6.8 had a choice there, "Everywhere" or "ChosenApps"; an app list
         * saved with "Everywhere" was not in use, so it is not read.
         */
        private const val CHOSEN = "ChosenApps"
        private const val EVERYWHERE = "Everywhere"

        private val PACKAGE = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

        /** Unknown or damaged parts fall back to the default, one by one. */
        fun decode(text: String?): CoverSettings {
            val p = text.orEmpty().split(',')
            val d = CoverSettings()
            return CoverSettings(
                style = CoverStyle.entries.firstOrNull { it.name == p.getOrNull(0) } ?: d.style,
                strength = p.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..10 } ?: d.strength,
                // "Medium" (45) was merged into High (40) with no other difference in judging: saved choices move up to High.
                sensitivity = CoverSensitivity.entries.firstOrNull { it.name == p.getOrNull(2) } ?: d.sensitivity,
                who = CoverWho.entries.firstOrNull { it.name == p.getOrNull(3) } ?: d.who,
                gray = p.getOrNull(4)?.toBooleanStrictOrNull() ?: d.gray,
                gender = CoverGender.entries.firstOrNull { it.name == p.getOrNull(5) } ?: d.gender,
                adult = p.getOrNull(6)?.toBooleanStrictOrNull() ?: d.adult,
                apps = if (p.getOrNull(7) == EVERYWHERE) d.apps else p.getOrNull(8)?.split(APPS)?.filter { it.matches(PACKAGE) }?.toSet() ?: d.apps,
                remind = p.getOrNull(9)?.toBooleanStrictOrNull() ?: d.remind,
            )
        }
    }
}

private fun kinds(who: CoverWho): Set<CoverWho> = if (who == CoverWho.Both) setOf(CoverWho.Faces, CoverWho.People) else setOf(who)

private fun genders(g: CoverGender): Set<CoverGender> = if (g == CoverGender.All) setOf(CoverGender.Women, CoverGender.Men) else setOf(g)
