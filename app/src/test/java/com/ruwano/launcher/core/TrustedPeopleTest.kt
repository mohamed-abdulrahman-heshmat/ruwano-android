package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TrustedPeopleTest {
    private val sara = TrustedPerson("Sara", "+20 100 123 4567")
    private val omar = TrustedPerson("Omar", "0111222333")
    private val nour = TrustedPerson("Nour", "0155666777")

    @Test fun oneThenASecondInTheOrderChosen() =
        assertEquals(listOf(sara, omar), TrustedPeople.put(TrustedPeople.put(emptyList(), 0, sara), 1, omar))

    @Test fun changingOneLeavesTheOther() {
        assertEquals(listOf(nour, omar), TrustedPeople.put(listOf(sara, omar), 0, nour))
        assertEquals(listOf(sara, nour), TrustedPeople.put(listOf(sara, omar), 1, nour))
    }

    @Test fun neverMoreThanTwo() = assertEquals(listOf(sara, omar), TrustedPeople.put(listOf(sara, omar), 2, nour))

    @Test fun theSameNumberIsOnePersonHoweverItIsWritten() {
        val again = TrustedPerson("Sara work", "+٢٠-100-1234567")
        assertEquals(listOf(again), TrustedPeople.put(listOf(sara), 1, again))
        assertEquals(listOf(again), TrustedPeople.put(listOf(omar, sara), 0, again))
    }

    @Test fun theSecondMovesUpWhenTheFirstIsRemoved() = assertEquals(listOf(omar), TrustedPeople.remove(listOf(sara, omar), 0))
}
