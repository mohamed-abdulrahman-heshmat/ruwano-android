package com.ruwano.launcher.core

/** One person the user chose to reach in a hard moment. */
data class TrustedPerson(val name: String, val number: String)

/**
 * The people to reach in a hard moment, in the order they were chosen: one, or two for when the first does not answer
 * (owner, 2026-12-24). No more: a longer list is one more thing to choose from in that minute. Pure, so it is unit-tested.
 */
object TrustedPeople {
    const val MAX = 2

    /** [person] at [index]; at the end of the list it is added. Someone already in the list is not there twice. */
    fun put(people: List<TrustedPerson>, index: Int, person: TrustedPerson): List<TrustedPerson> {
        val next = people.toMutableList()
        if (index in next.indices) next[index] = person else next += person
        return next.filter { it === person || digits(it.number) != digits(person.number) }.take(MAX)
    }

    /** Without the person at [index]; the one after moves up. */
    fun remove(people: List<TrustedPerson>, index: Int): List<TrustedPerson> = people.filterIndexed { i, _ -> i != index }

    /** "+20 100 123" and "+20100123" are one number, in any digits. */
    private fun digits(number: String) =
        number.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }.map { it.digitToIntOrNull()?.toString() ?: it }.joinToString("")
}
