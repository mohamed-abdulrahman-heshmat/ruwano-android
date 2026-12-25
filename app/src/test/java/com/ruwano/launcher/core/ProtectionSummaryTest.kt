package com.ruwano.launcher.core

import com.ruwano.launcher.core.ProtectionSummary.FilterStatus
import com.ruwano.launcher.core.ProtectionSummary.Next
import com.ruwano.launcher.core.ProtectionSummary.Part
import com.ruwano.launcher.core.ProtectionSummary.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The top of the Protection page: it never says more than was checked, and names one next step. */
class ProtectionSummaryTest {
    private val all = SummaryFacts(
        guardian = true, isHome = true, uninstallOn = true, filterWanted = true, filterRuns = true, filterHasApps = true,
        lookupsReach = true, resolverReach = true, guardEnabled = true, guardWorks = true,
        appGuardRuns = true, appGuardLost = false, appGuardStopped = false, coverRuns = true,
    )

    @Test fun everythingWorks() {
        assertEquals(Part.entries.toList(), ProtectionSummary.on(all))
        assertNull(ProtectionSummary.next(all))
    }

    @Test fun whatIsNotCheckedYetIsNeitherOnNorAFault() {
        val f = all.copy(isHome = null, lookupsReach = null, resolverReach = null, guardWorks = null)
        assertEquals(listOf(Part.AppGuard, Part.Uninstall, Part.Cover), ProtectionSummary.on(f))
        assertNull(ProtectionSummary.next(f))
        // And it is said, so an empty list never reads "nothing is working" while something is being asked.
        assertEquals(listOf(Part.Filter, Part.SettingsGuard), ProtectionSummary.unchecked(f))
        assertEquals(emptyList<Part>(), ProtectionSummary.unchecked(all))
    }

    @Test fun aFilterWithNoAppsFiltersNothing() {
        val f = all.copy(filterHasApps = false)
        assertEquals(false, Part.Filter in ProtectionSummary.on(f))
        assertEquals(false, Part.Filter in ProtectionSummary.unchecked(f.copy(lookupsReach = null)))
        assertEquals(Next(Step.FilterEmpty, fault = true), ProtectionSummary.next(f))
        // It keeps no browser from its sites, so its service does not matter; Private DNS closes a Guardian's apps, so it does.
        assertEquals(Next(Step.FilterEmpty, fault = true), ProtectionSummary.next(f.copy(resolverReach = false)))
        assertEquals(Next(Step.FilterSkipped, fault = true), ProtectionSummary.next(f.copy(lookupsReach = false)))
    }

    @Test fun anAppGuardThatAndroidStoppedIsAFault() {
        val f = all.copy(appGuardRuns = false, appGuardStopped = true)
        assertEquals(false, Part.AppGuard in ProtectionSummary.on(f))
        assertEquals(Next(Step.AppGuardStopped, fault = true), ProtectionSummary.next(f))
    }

    @Test fun aFilterThatIsGoneAroundIsNotOn() {
        val skipped = all.copy(lookupsReach = false)
        assertEquals(false, Part.Filter in ProtectionSummary.on(skipped))
        assertEquals(Next(Step.FilterSkipped, fault = true), ProtectionSummary.next(skipped))
        val offline = all.copy(resolverReach = false)
        assertEquals(false, Part.Filter in ProtectionSummary.on(offline))
        assertEquals(Next(Step.FilterOffline, fault = true), ProtectionSummary.next(offline))
        // An answer left from before the filter stopped does not make it on.
        assertEquals(Next(Step.FilterStart, fault = true), ProtectionSummary.next(all.copy(filterRuns = false)))
    }

    @Test fun theTwoGuardsHaveARowOfTheirOwn() {
        assertEquals(listOf(Part.SettingsGuard, Part.AppGuard), ProtectionSummary.strongParts(all))
        assertEquals(false, ProtectionSummary.strongFault(all))
        // Still connecting: not named as working, and not a fault.
        val asking = all.copy(guardWorks = null)
        assertEquals(listOf(Part.AppGuard), ProtectionSummary.strongParts(asking))
        assertEquals(false, ProtectionSummary.strongFault(asking))
        assertEquals(true, ProtectionSummary.strongFault(all.copy(guardWorks = false)))
        assertEquals(true, ProtectionSummary.strongFault(all.copy(appGuardRuns = false, appGuardLost = true)))
        // Off is a gap with a Guardian, and a choice without one.
        val off = all.copy(guardEnabled = false, guardWorks = false)
        assertEquals(true, ProtectionSummary.strongFault(off))
        assertEquals(false, ProtectionSummary.strongFault(off.copy(guardian = false)))
    }

    @Test fun withAGuardianAGapIsAFault() {
        val off = all.copy(uninstallOn = false, guardEnabled = false, guardWorks = false)
        assertEquals(Next(Step.Uninstall, fault = true), ProtectionSummary.next(off))
        assertEquals(Next(Step.GuardOn, fault = true), ProtectionSummary.next(off.copy(uninstallOn = true)))
        assertEquals(Next(Step.GuardStuck, fault = true), ProtectionSummary.next(all.copy(guardWorks = false)))
    }

    @Test fun inATrialTheSameGapIsASuggestion() {
        val trial = all.copy(
            guardian = false, uninstallOn = false, filterWanted = false, filterRuns = false, lookupsReach = null,
            resolverReach = null, guardEnabled = false, guardWorks = false, appGuardRuns = false, coverRuns = false,
        )
        assertEquals(emptyList<Part>(), ProtectionSummary.on(trial))
        assertEquals(Next(Step.Uninstall, fault = false), ProtectionSummary.next(trial))
        assertEquals(Next(Step.FilterStart, fault = false), ProtectionSummary.next(trial.copy(uninstallOn = true)))
        assertEquals(Next(Step.GuardOn, fault = false), ProtectionSummary.next(trial.copy(uninstallOn = true, filterWanted = true, filterRuns = true)))
        // A fault comes before any suggestion.
        assertEquals(Next(Step.Home, fault = true), ProtectionSummary.next(trial.copy(isHome = false)))
        assertEquals(Next(Step.AppGuardLost, fault = true), ProtectionSummary.next(trial.copy(appGuardLost = true, appGuardRuns = true)))
    }

    @Test fun theFilterHasOneStateEverywhere() {
        fun status(wanted: Boolean = true, runs: Boolean = true, apps: Boolean = true, lookups: Boolean? = true, resolver: Boolean? = true) =
            ProtectionSummary.filterStatus(wanted, runs, apps, lookups, resolver)
        assertEquals(FilterStatus.Running, status())
        assertEquals(FilterStatus.Unchecked, status(lookups = null))
        assertEquals(FilterStatus.Unchecked, status(resolver = null))
        // Each one wins over all that follow it.
        assertEquals(FilterStatus.Unreachable, status(lookups = null, resolver = false))
        assertEquals(FilterStatus.NoApps, status(apps = false, lookups = null, resolver = false))
        assertEquals(FilterStatus.Skipped, status(apps = false, lookups = false, resolver = false))
        assertEquals(FilterStatus.NotRunning, status(runs = false, apps = false, lookups = false, resolver = false))
        assertEquals(FilterStatus.Off, status(wanted = false, runs = false, apps = false, lookups = false, resolver = false))
    }

    @Test fun setupsFilterLineSaysOnOnlyWhenItWasSeenToWork() {
        fun line(running: Boolean = true, apps: Boolean = true, lookups: Boolean? = true, resolver: Boolean? = true) =
            ProtectionSummary.filterLine(ProtectionSummary.filterStatus(running, running, apps, lookups, resolver))
        assertEquals(ProtectionSummary.FilterLine.On, line())
        assertEquals(ProtectionSummary.FilterLine.Unsure, line(resolver = null))
        assertEquals(ProtectionSummary.FilterLine.Off, line(running = false))
        assertEquals(ProtectionSummary.FilterLine.Unsure, line(lookups = null))
        listOf(line(apps = false), line(lookups = false), line(resolver = false), line(lookups = null, resolver = false))
            .forEach { assertEquals(ProtectionSummary.FilterLine.Fault, it) }
    }
}
