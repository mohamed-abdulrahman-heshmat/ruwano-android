package com.ruwano.launcher.core

/** What the top of the Protection page is told. Every value is read from the phone; null means "not checked yet". */
data class SummaryFacts(
    val guardian: Boolean,
    val isHome: Boolean?,
    val uninstallOn: Boolean,
    val filterWanted: Boolean,
    val filterRuns: Boolean,
    /** It has an app to work in; on a phone without a browser it can run and filter nothing. */
    val filterHasApps: Boolean,
    /** The phone's lookups reach the running filter (Private DNS can go around it). */
    val lookupsReach: Boolean?,
    /** The filter's service answers. */
    val resolverReach: Boolean?,
    /** Settings guard is switched on in Android. */
    val guardEnabled: Boolean,
    /** And really connected. */
    val guardWorks: Boolean?,
    val appGuardRuns: Boolean,
    /** App guard is wanted, and Android took a permission away. */
    val appGuardLost: Boolean,
    /** App guard is wanted and allowed, had its time to start, and does not run. */
    val appGuardStopped: Boolean,
    val coverRuns: Boolean,
)

/**
 * The summary on top of the Protection page (owner, 2026-12-23): what works now, and the one next step. No score and no
 * "3 of 5": the parts overlap (Settings guard covers what App guard does), so a count would say nothing true.
 */
object ProtectionSummary {
    enum class Part { Filter, SettingsGuard, AppGuard, Uninstall, Cover }

    enum class Step { Home, Uninstall, FilterStart, FilterEmpty, FilterSkipped, FilterOffline, GuardStuck, GuardOn, AppGuardLost, AppGuardStopped }

    /** [fault]: something wanted does not work, or a Guardian's protection has a gap. Otherwise it is a suggestion. */
    data class Next(val step: Step, val fault: Boolean)

    /** Only what was checked and works. Something not checked yet is left out: it is not "on". */
    fun on(f: SummaryFacts): List<Part> = buildList {
        if (status(f) == FilterStatus.Running) add(Part.Filter)
        if (f.guardEnabled && f.guardWorks == true) add(Part.SettingsGuard)
        if (f.appGuardRuns && !f.appGuardLost) add(Part.AppGuard)
        if (f.uninstallOn) add(Part.Uninstall)
        if (f.coverRuns) add(Part.Cover)
    }

    /** Switched on, and the check has not answered yet: said as that, neither "on" nor "nothing". */
    fun unchecked(f: SummaryFacts): List<Part> = buildList {
        if (status(f) == FilterStatus.Unchecked) add(Part.Filter)
        if (f.guardEnabled && f.guardWorks == null) add(Part.SettingsGuard)
    }

    /** The filter in one line, at the end of setup. On only when it was seen to work; running alone proves nothing. */
    enum class FilterLine { On, Unsure, Fault, Off }

    fun filterLine(status: FilterStatus): FilterLine = when (status) {
        FilterStatus.Off, FilterStatus.NotRunning -> FilterLine.Off
        // Known not to work: said as that. "Not checked yet" would have the person wait for an answer that already came.
        FilterStatus.Skipped, FilterStatus.NoApps, FilterStatus.Unreachable -> FilterLine.Fault
        FilterStatus.Unchecked -> FilterLine.Unsure
        FilterStatus.Running -> FilterLine.On
    }

    /** The website filter as it is now. Every place that names its state asks [filterStatus], so no two say different things. */
    enum class FilterStatus { Off, NotRunning, Skipped, NoApps, Unreachable, Unchecked, Running }

    /**
     * One state, the most important first (council, 2026-12-25). Private DNS comes before "no apps": it closes the apps of a
     * Guardian's phone, so its cause has to show. "No apps" comes before "unreachable": a filter that filters nothing keeps no
     * browser from its sites. Running only when both checks answered.
     */
    fun filterStatus(wanted: Boolean, runs: Boolean, hasApps: Boolean, lookupsReach: Boolean?, resolverReach: Boolean?): FilterStatus = when {
        !wanted -> FilterStatus.Off
        !runs -> FilterStatus.NotRunning
        lookupsReach == false -> FilterStatus.Skipped
        !hasApps -> FilterStatus.NoApps
        resolverReach == false -> FilterStatus.Unreachable
        lookupsReach == null || resolverReach == null -> FilterStatus.Unchecked
        else -> FilterStatus.Running
    }

    private fun status(f: SummaryFacts) = filterStatus(f.filterWanted, f.filterRuns, f.filterHasApps, f.lookupsReach, f.resolverReach)

    /** Faults first, the widest gap leading; then what would add the most. Null when neither is known. */
    fun next(f: SummaryFacts): Next? = fault(f)?.let { Next(it, fault = true) } ?: suggestion(f)?.let { Next(it, fault = false) }

    /** The two guards behind the "Stronger protection" row, only what works. */
    fun strongParts(f: SummaryFacts): List<Part> = on(f).filter { it == Part.SettingsGuard || it == Part.AppGuard }

    /** One of the two is wanted and does not work, or a Guardian's phone has no Settings guard. */
    fun strongFault(f: SummaryFacts): Boolean =
        (f.guardEnabled && f.guardWorks == false) || (f.guardian && !f.guardEnabled) || f.appGuardLost || f.appGuardStopped

    private fun fault(f: SummaryFacts): Step? = when {
        f.isHome == false -> Step.Home
        f.guardian && !f.uninstallOn -> Step.Uninstall
        f.filterWanted && !f.filterRuns -> Step.FilterStart
        f.filterWanted && f.lookupsReach == false -> Step.FilterSkipped
        f.filterWanted && !f.filterHasApps -> Step.FilterEmpty
        f.guardEnabled && f.guardWorks == false -> Step.GuardStuck
        f.guardian && !f.guardEnabled -> Step.GuardOn
        f.appGuardLost -> Step.AppGuardLost
        f.appGuardStopped -> Step.AppGuardStopped
        // Last: usually the network's doing, and it passes by itself.
        f.filterWanted && f.resolverReach == false -> Step.FilterOffline
        else -> null
    }

    private fun suggestion(f: SummaryFacts): Step? = when {
        !f.uninstallOn -> Step.Uninstall
        !f.filterWanted -> Step.FilterStart
        !f.guardEnabled -> Step.GuardOn
        else -> null
    }
}
