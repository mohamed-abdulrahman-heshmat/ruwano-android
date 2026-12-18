package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The screen cover's choices, rules and tiles at their edges, and the screens that are never covered. */
class CoverEdgesTest {
    private val base = CoverSettings(apps = setOf("com.a.chat", "com.b.video"))

    // ---- What counts as covering less ----

    @Test fun emptyingTheAppListCoversMoreAndIsNoLoosening() {
        assertFalse(base.loosenedBy(base.copy(apps = emptySet())))
        assertTrue(base.loosenedBy(base.copy(apps = setOf("com.a.chat"))))
        assertTrue(base.loosenedBy(base.copy(apps = setOf("com.c.other"))))
        assertFalse(base.loosenedBy(base.copy(apps = base.apps + "com.c.other")))
    }

    @Test fun aChangeThatTightensOneThingAndLoosensAnotherIsALoosening() {
        val next = base.copy(sensitivity = CoverSensitivity.Highest, strength = base.strength - 1)
        assertTrue(base.loosenedBy(next))
    }

    @Test fun everySensitivityStepDownLoosensAndEveryStepUpTightens() {
        val levels = listOf(CoverSensitivity.Highest, CoverSensitivity.High, CoverSensitivity.Low)
        for (i in levels.indices) {
            for (j in levels.indices) {
                assertEquals(j > i, base.copy(sensitivity = levels[i]).loosenedBy(base.copy(sensitivity = levels[j])))
            }
        }
    }

    @Test fun peopleToBothTightensAndPeopleToFacesLoosens() {
        val people = base.copy(who = CoverWho.People)
        assertFalse(people.loosenedBy(base.copy(who = CoverWho.Both)))
        assertTrue(people.loosenedBy(base.copy(who = CoverWho.Faces)))
        assertFalse(base.copy(gender = CoverGender.Women).loosenedBy(base.copy(gender = CoverGender.All)))
        assertTrue(base.copy(gender = CoverGender.Women).loosenedBy(base.copy(gender = CoverGender.Men)))
    }

    @Test fun turningExplicitPicturesOrTheReminderOnIsNoLoosening() {
        val off = base.copy(adult = false, remind = false)
        assertFalse(off.loosenedBy(base))
        assertFalse(base.loosenedBy(base))
    }

    // ---- The saved text ----

    @Test fun noTextAndEmptyTextAreTheDefaults() {
        assertEquals(CoverSettings(), CoverSettings.decode(null))
        assertEquals(CoverSettings(), CoverSettings.decode(""))
        assertEquals(CoverSettings(), CoverSettings.decode(",,,,,,,,,"))
    }

    @Test fun aStrengthOutsideOneToTenFallsBackToTheDefault() {
        for (s in listOf("0", "11", "-3", "5.5", "")) {
            assertEquals(CoverSettings.DEFAULT_STRENGTH, CoverSettings.decode("Blur,$s,High,Both,false,All,true").strength)
        }
        assertEquals(1, CoverSettings.decode("Blur,1").strength)
        assertEquals(10, CoverSettings.decode("Blur,10").strength)
    }

    @Test fun anOldMediumSensitivityMovesUpToHigh() {
        assertEquals(CoverSensitivity.High, CoverSettings.decode("Pixelate,5,Medium").sensitivity)
        assertEquals(CoverSensitivity.High, CoverSettings.decode("Pixelate,5,high").sensitivity)
    }

    @Test fun aDamagedExplicitOrReminderSwitchStaysOn() {
        val s = CoverSettings.decode("Pixelate,5,High,Both,false,All,no,ChosenApps,com.a.b,1")
        assertTrue(s.adult)
        assertTrue(s.remind)
    }

    @Test fun everyChoiceSurvivesSaving() {
        for (style in CoverStyle.entries) {
            for (who in CoverWho.entries) {
                for (gender in CoverGender.entries) {
                    val s = CoverSettings(style, 3, CoverSensitivity.Low, who, true, gender, false, setOf("com.x.y"), false)
                    assertEquals(s, CoverSettings.decode(s.encode()))
                }
            }
        }
    }

    @Test fun theBlockSizeIsAtLeastTwoAndFollowsOnlyTheClampedStrength() {
        assertEquals(2, CoverSettings(strength = 1).block(10, 10))
        assertEquals(2, CoverSettings().block(0, 0))
        assertEquals(CoverSettings(strength = 1).block(1000, 2000), CoverSettings(strength = -7).block(1000, 2000))
        assertEquals(CoverSettings(strength = 10).block(1000, 2000), CoverSettings(strength = 99).block(1000, 2000))
        assertTrue(CoverSettings(strength = 10).block(1000, 2000) > CoverSettings(strength = 1).block(1000, 2000))
    }

    // ---- Found areas ----

    private fun a(l: Float, t: Float, r: Float, b: Float, s: Float = 0.9f, k: CoverKind = CoverKind.Face) =
        CoverArea(l, t, r, b, s, k)

    @Test fun overlapIsOneForTheSameBoxZeroForBoxesApartAndTheSameBothWays() {
        val x = a(0.1f, 0.1f, 0.3f, 0.3f)
        val y = a(0.2f, 0.2f, 0.4f, 0.4f)
        assertEquals(1f, CoverRules.overlap(x, x), 1e-6f)
        assertEquals(0f, CoverRules.overlap(x, a(0.5f, 0.5f, 0.6f, 0.6f)), 0f)
        assertEquals(CoverRules.overlap(x, y), CoverRules.overlap(y, x), 1e-6f)
        assertEquals(0f, CoverRules.overlap(a(0.1f, 0.1f, 0.1f, 0.1f), a(0.1f, 0.1f, 0.1f, 0.1f)), 0f)
    }

    @Test fun aFaceAndAPersonInTheSamePlaceAreNotMerged() {
        val face = a(0.1f, 0.1f, 0.3f, 0.3f)
        val person = face.copy(kind = CoverKind.Person)
        assertFalse(CoverRules.same(face, person, CoverRules.OVERLAP))
        assertEquals(2, CoverRules.keep(listOf(face, person)).size)
    }

    @Test fun tinyBoxesAreDroppedAndTheListIsCapped() {
        assertEquals(0, CoverRules.keep(listOf(a(0.1f, 0.1f, 0.105f, 0.5f))).size)
        val many = (0 until 80).map { i ->
            val x = (i % 10) * 0.1f
            val y = (i / 10) * 0.12f
            a(x, y, x + 0.05f, y + 0.05f, 0.5f + i / 1000f)
        }
        val kept = CoverRules.keep(many)
        assertEquals(CoverRules.MAX_AREAS, kept.size)
        assertTrue(kept.all { it.score >= many.sortedByDescending { m -> m.score }[CoverRules.MAX_AREAS - 1].score })
    }

    @Test fun aScoreExactlyAtTheStrictnessIsKept() {
        assertEquals(1, CoverRules.keep(listOf(a(0.1f, 0.1f, 0.3f, 0.3f, s = 0.4f)), strictness = 40).size)
        assertEquals(0, CoverRules.keep(listOf(a(0.1f, 0.1f, 0.3f, 0.3f, s = 0.39f)), strictness = 40).size)
    }

    @Test fun aShrunkOrMovedCoverUncoversAndAGrownOneDoesNot() {
        val before = listOf(a(0.2f, 0.2f, 0.4f, 0.4f))
        assertTrue(CoverRules.uncovers(before, listOf(a(0.25f, 0.2f, 0.4f, 0.4f))))
        assertTrue(CoverRules.uncovers(before, emptyList()))
        assertFalse(CoverRules.uncovers(before, listOf(a(0.1f, 0.1f, 0.5f, 0.5f))))
        assertFalse(CoverRules.uncovers(emptyList(), emptyList()))
    }

    @Test fun anEmptyAreaIsNeverAPictureOfACover() {
        assertFalse(CoverRules.hidden(a(0.2f, 0.2f, 0.2f, 0.4f), listOf(a(0f, 0f, 1f, 1f))))
        assertTrue(CoverRules.hidden(a(0.2f, 0.2f, 0.4f, 0.4f), listOf(a(0f, 0f, 1f, 1f))))
    }

    @Test fun aSecondLookUnderTheLowestScoreDoesNotConfirm() {
        val first = a(0.2f, 0.2f, 0.4f, 0.4f, s = 0.5f)
        assertFalse(CoverRules.confirms(first, first.copy(score = CoverRules.SECOND_LOOK_MIN - 0.01f)))
        assertTrue(CoverRules.confirms(first, first.copy(score = CoverRules.SECOND_LOOK_MIN)))
        assertFalse(CoverRules.confirms(first, first.copy(kind = CoverKind.Person)))
        assertFalse(CoverRules.confirms(first, a(0.6f, 0.6f, 0.8f, 0.8f)))
    }

    @Test fun aGrownCoverStaysInsideThePicture() {
        val g = CoverRules.grow(a(0f, 0f, 1f, 1f))
        assertEquals(listOf(0f, 0f, 1f, 1f), listOf(g.left, g.top, g.right, g.bottom))
        val corner = CoverRules.cover(a(0.95f, 0.95f, 1f, 1f).copy(photo = Extent(-0.2f, -0.2f, 1.3f, 1.3f)))
        assertTrue(corner.left >= 0f && corner.top >= 0f && corner.right <= 1f && corner.bottom <= 1f)
    }

    @Test fun aCoverThatScrollsOffTheScreenIsGoneAndTheWholeScreenNeverMoves() {
        val c = a(0.2f, 0.2f, 0.4f, 0.4f)
        assertNull(CoverRules.shift(c, 0.4f))
        assertNull(CoverRules.shift(c, -0.8f))
        val half = CoverRules.shift(c, 0.3f)!!
        assertEquals(0f, half.top, 0f)
        assertEquals(0.1f, half.bottom, 1e-6f)
        val whole = a(0f, 0f, 1f, 1f)
        assertTrue(CoverRules.shift(whole, 0.5f) === whole)
        assertTrue(CoverRules.moveBy(whole, 0.5f, 0.5f) === whole)
        assertNull(CoverRules.moveBy(c, -0.4f, 0f))
        assertNull(CoverRules.moveBy(c, 0f, 0.8f))
    }

    @Test fun aPhotoThatScrollsAwayIsLeftOffItsFace() {
        val c = a(0.2f, 0.5f, 0.4f, 0.7f).copy(photo = Extent(0.1f, 0.1f, 0.5f, 0.3f))
        val moved = CoverRules.shift(c, 0.35f)!!
        assertNull(moved.photo)
    }

    @Test fun cornersAreRoundButNeverMoreThanHalfTheShortSide() {
        assertEquals(0, CoverRules.cornerRadius(0f, 100f))
        assertEquals(3, CoverRules.cornerRadius(6f, 100f))
        assertEquals(10, CoverRules.cornerRadius(50f, 50f))
        assertEquals(40, CoverRules.cornerRadius(2_000f, 3_000f))
    }

    // ---- The squares the models look at ----

    @Test fun aSquarePictureHasNoLargeSquaresBesidesItself() {
        assertEquals(emptyList<CoverTiles.Tile>(), CoverTiles.large(1000, 1000))
        assertEquals(emptyList<CoverTiles.Tile>(), CoverTiles.large(1000, 1250))
        assertTrue(CoverTiles.large(1000, 1251).isNotEmpty())
    }

    @Test fun theSquaresCoverTheWholePictureAndStayInsideIt() {
        for ((w, h) in listOf(1080 to 2400, 720 to 1600, 2400 to 1080, 100 to 101, 3 to 3)) {
            for (tiles in listOf(CoverTiles.large(w, h), CoverTiles.small(w, h))) {
                if (tiles.isEmpty()) continue
                assertTrue(tiles.all { it.x >= 0 && it.y >= 0 && it.x + it.size <= w && it.y + it.size <= h })
                assertEquals(w, tiles.maxOf { it.x + it.size })
                assertEquals(h, tiles.maxOf { it.y + it.size })
                assertEquals(0, tiles.minOf { it.x })
                assertEquals(0, tiles.minOf { it.y })
                // Neighbours overlap, so a face on a seam is whole in one of them.
                val xs = tiles.map { it.x }.distinct().sorted()
                assertTrue(xs.zipWithNext().all { (p, q) -> q - p < tiles[0].size })
            }
        }
    }

    @Test fun theSecondLookSquareStaysInsideThePictureAtEveryCorner() {
        for (face in listOf(a(0f, 0f, 0.05f, 0.03f), a(0.95f, 0.97f, 1f, 1f), a(0.4f, 0.4f, 0.6f, 0.6f), a(0f, 0f, 1f, 1f))) {
            val t = CoverTiles.around(face, 1080, 2400)
            assertTrue(t.x >= 0 && t.y >= 0 && t.x + t.size <= 1080 && t.y + t.size <= 2400)
            assertTrue(t.size >= 8)
        }
        val tiny = CoverTiles.around(a(0.4f, 0.4f, 0.6f, 0.6f), 4, 6)
        assertEquals(4, tiny.size)
    }

    // ---- Screens that are never covered ----

    @Test fun aCallLetsOnlyThePhoneAppThroughAndNeverAnAppThatIsNotPartOfThePhone() {
        assertTrue(SystemPass.covers("com.android.dialer", essential = true, callActive = true, settingsOpened = false, callApp = true))
        assertFalse(SystemPass.covers("com.android.camera", essential = true, callActive = true, settingsOpened = false, callApp = false))
        assertFalse(SystemPass.covers("com.android.dialer", essential = true, callActive = false, settingsOpened = false, callApp = true))
        assertFalse(SystemPass.covers("com.evil.settings", essential = false, callActive = false, settingsOpened = true, callApp = false))
        assertTrue(SystemPass.covers("com.android.settings", essential = true, callActive = false, settingsOpened = true, callApp = false))
        assertFalse(SystemPass.covers("com.android.camera", essential = true, callActive = false, settingsOpened = true, callApp = false))
    }

    @Test fun settingsPackagesAreKnownByName() {
        assertTrue(SystemPass.isSettingsPackage("com.android.settings"))
        assertTrue(SystemPass.isSettingsPackage("com.samsung.android.SETTINGS.intelligence"))
        assertTrue(SystemPass.isSettingsPackage("com.google.android.permissioncontroller"))
        assertFalse(SystemPass.isSettingsPackage(null))
        assertFalse(SystemPass.isSettingsPackage("com.android.chrome"))
    }

    @Test fun onlyTheLockCheckScreensOfSettingsPass() {
        assertTrue(SystemPass.isLockCheck("com.android.settings", "com.android.settings.password.ConfirmLockPassword"))
        assertTrue(SystemPass.isLockCheck("com.android.settings", "ConfirmDeviceCredentialActivity"))
        assertFalse(SystemPass.isLockCheck("com.android.settings", "com.android.settings.password.ChooseLockGeneric"))
        assertFalse(SystemPass.isLockCheck("com.android.settings", null))
        assertFalse(SystemPass.isLockCheck("com.other.app", "ConfirmLockPassword"))
    }

    @Test fun onlyPermissionStepsGiveSettingsAPassAndTheAppPageOnlyInsideProtection() {
        assertFalse(SystemPass.grants(null, guardian = false, protectionOpen = true))
        assertFalse(SystemPass.grants("android.settings.SETTINGS", guardian = false, protectionOpen = true))
        assertTrue(SystemPass.grants("android.settings.VPN_SETTINGS", guardian = false, protectionOpen = false))
        assertFalse(SystemPass.grants("android.settings.VPN_SETTINGS", guardian = true, protectionOpen = false))
        assertTrue(SystemPass.grants("android.settings.VPN_SETTINGS", guardian = true, protectionOpen = true))
        assertFalse(SystemPass.grants("android.settings.APPLICATION_DETAILS_SETTINGS", guardian = false, protectionOpen = false))
        assertTrue(SystemPass.grants("android.settings.APPLICATION_DETAILS_SETTINGS", guardian = true, protectionOpen = true))
    }
}
