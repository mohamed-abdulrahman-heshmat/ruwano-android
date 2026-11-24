package com.ruwano.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverLoosenTest {
    private val base = CoverSettings()

    @Test fun lowerSensitivityLoosens() = assertTrue(base.loosenedBy(base.copy(sensitivity = CoverSensitivity.Low)))

    @Test fun higherSensitivityTightens() = assertFalse(base.loosenedBy(base.copy(sensitivity = CoverSensitivity.Highest)))

    @Test fun lowerStrengthLoosens() = assertTrue(base.loosenedBy(base.copy(strength = base.strength - 1)))

    @Test fun higherStrengthTightens() = assertFalse(base.loosenedBy(base.copy(strength = base.strength + 1)))

    @Test fun bothToFacesLoosens() = assertTrue(base.loosenedBy(base.copy(who = CoverWho.Faces)))

    @Test fun facesToPeopleLoosens() =
        assertTrue(base.copy(who = CoverWho.Faces).loosenedBy(base.copy(who = CoverWho.People)))

    @Test fun facesToBothTightens() = assertFalse(base.copy(who = CoverWho.Faces).loosenedBy(base))

    @Test fun allToWomenLoosens() = assertTrue(base.loosenedBy(base.copy(gender = CoverGender.Women)))

    @Test fun menToAllTightens() = assertFalse(base.copy(gender = CoverGender.Men).loosenedBy(base))

    @Test fun explicitOffLoosens() = assertTrue(base.loosenedBy(base.copy(adult = false)))

    @Test fun remindOffLoosens() = assertTrue(base.loosenedBy(base.copy(remind = false)))

    @Test fun looksAreNotLoosening() =
        assertFalse(base.loosenedBy(base.copy(style = CoverStyle.Black, gray = true)))

    @Test fun appRemovedLoosens() =
        assertTrue(base.copy(apps = setOf("a", "b")).loosenedBy(base.copy(apps = setOf("a"))))

    @Test fun appAddedTightens() =
        assertFalse(base.copy(apps = setOf("a")).loosenedBy(base.copy(apps = setOf("a", "b"))))

    @Test fun firstChoiceIsSetup() = assertFalse(base.loosenedBy(base.copy(apps = setOf("a"))))
}
