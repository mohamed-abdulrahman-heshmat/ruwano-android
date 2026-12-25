package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.GuardPass
import com.ruwano.launcher.core.RuleReach
import com.ruwano.launcher.data.GuardState
import com.ruwano.launcher.data.StrongLayer
import com.ruwano.launcher.data.SystemScreens
import com.ruwano.launcher.ui.ArrowAction
import com.ruwano.launcher.ui.RuwanoSpace12
import com.ruwano.launcher.ui.RuwanoSpace4
import com.ruwano.launcher.ui.RuwanoTextPrimary
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.StatusKind
import com.ruwano.launcher.ui.StatusNote

/**
 * Beside a rule that closes apps: one line when it does less than it says on this phone now ([RuleReach]), and the way to
 * change that. Draws nothing when the rule holds everywhere.
 *
 * @param countsTime the rule is a daily limit: it also needs usage access.
 * @param onProtection opens the Protection page, where the Settings guard is; null where the person is there already, or
 * where the PIN is in between.
 * @param onSystemScreen Android's settings are about to open from here (see [CoverAppsBlock]).
 */
@Composable
internal fun ReachNote(
    modifier: Modifier = Modifier,
    countsTime: Boolean = false,
    onProtection: (() -> Unit)? = null,
    onSystemScreen: () -> Unit = {},
) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    // Back from Android's settings: read it again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val guard by GuardState.connected.collectAsStateWithLifecycle()
    val reach = remember(refresh, guard, countsTime) {
        RuleReach.of(
            guardOn = StrongLayer.guardWorking(context) != false,
            watcherOn = StrongLayer.watcherRunning(context),
            usageAccess = StrongLayer.hasUsageAccess(context),
            countsTime = countsTime,
        )
    }
    val askUsage = rememberUsageAccessAsk(onSystemScreen)
    when (reach) {
        RuleReach.Everywhere -> Unit
        RuleReach.FromRuwanoOnly -> Column(modifier) {
            StatusNote(stringResource(R.string.reach_from_ruwano), StatusKind.Warning)
            if (onProtection != null) ArrowAction(stringResource(R.string.gate_open_protection), onProtection, Modifier.padding(top = RuwanoSpace12))
        }
        RuleReach.TimeNotCounted -> Column(modifier) {
            StatusNote(stringResource(R.string.reach_no_time), StatusKind.Warning)
            ArrowAction(stringResource(R.string.cover_front_allow), askUsage, Modifier.padding(top = RuwanoSpace12))
        }
    }
}

/**
 * In a search: an installed app that "Apps where adult content is shared" keeps closed, with the reason and the way to it.
 * The search said "No apps found" for Telegram on a phone that has it (council, 2026-12-23).
 */
@Composable
internal fun ClosedAppNote(label: String, reason: String, onProtection: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(vertical = RuwanoSpace12)) {
        Text(stringResource(R.string.blocked_closed_title, label), style = MaterialTheme.typography.titleMedium, color = RuwanoTextPrimary)
        Text(reason, style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary, modifier = Modifier.padding(top = RuwanoSpace4))
        if (onProtection != null) ArrowAction(stringResource(R.string.gate_open_protection), onProtection, Modifier.padding(top = RuwanoSpace12))
    }
}

/** Opens Android's usage-access screen, through its notice first (the same one everywhere). */
@Composable
internal fun rememberUsageAccessAsk(onSystemScreen: () -> Unit): () -> Unit {
    val context = LocalContext.current
    var disclose by rememberSaveable { mutableStateOf(false) }
    if (disclose) {
        // Android's Usage access screen is reached only through this notice (the same one as on Protection).
        DisclosureDialog(
            title = stringResource(R.string.usage_disclosure_title),
            body = stringResource(R.string.usage_disclosure_body),
            continueLabel = stringResource(R.string.usage_disclosure_continue),
            onContinue = {
                disclose = false
                // In child mode the Settings guard closes this Android screen; the guardian, behind the PIN here,
                // gets a short window to use it.
                GuardState.pass.grant(GuardPass.Kind.UsageAccess, GuardPass.USAGE_MS)
                onSystemScreen()
                if (!SystemScreens.open(context, SystemScreens.usageAccess(context))) {
                    android.widget.Toast.makeText(context, R.string.screen_not_available, android.widget.Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = { disclose = false },
        )
    }
    return { disclose = true }
}
