package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoWhite

/**
 * The privacy policy, inside the app (user test 2, P3). The Settings row used to open a web page that was
 * empty, and a child phone may have no approved browser at all. Every sentence here describes what the
 * code does; change the text whenever that changes.
 */
@Composable
fun PrivacyPage(onBack: () -> Unit) {
    val sections = listOf(
        R.string.privacy_h_phone to R.string.privacy_p_phone,
        R.string.privacy_h_filter to R.string.privacy_p_filter,
        R.string.privacy_h_cover to R.string.privacy_p_cover,
        R.string.privacy_h_guard to R.string.privacy_p_guard,
        R.string.privacy_h_permissions to R.string.privacy_p_permissions,
        R.string.privacy_h_child to R.string.privacy_p_child,
        R.string.privacy_h_delete to R.string.privacy_p_delete,
    )
    PageFrame(stringResource(R.string.settings_privacy), onBack) {
        Text(stringResource(R.string.privacy_intro), fontSize = 17.sp, lineHeight = 24.sp, color = RuwanoWhite)
        sections.forEach { (heading, body) ->
            Text(
                stringResource(heading),
                fontSize = 19.sp,
                lineHeight = 25.sp,
                color = RuwanoWhite,
                modifier = Modifier.padding(top = 24.dp, bottom = 6.dp),
            )
            Text(stringResource(body), style = androidx.compose.material3.MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
        }
        Text(
            stringResource(R.string.privacy_updated),
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            color = RuwanoMuted,
            modifier = Modifier.padding(top = 24.dp, bottom = 16.dp),
        )
    }
}

@Composable
fun HelpPage(onBack: () -> Unit, guardian: Boolean = false) {
    val items = listOf(
        R.string.help_q1 to R.string.help_a1,
        R.string.help_q2 to R.string.help_a2,
        R.string.help_q3 to R.string.help_a3,
        R.string.help_q4 to R.string.help_a4,
        R.string.help_q5 to R.string.help_a5,
        R.string.help_q6 to R.string.help_a6,
        R.string.help_q7 to R.string.help_a7,
        R.string.help_q8 to R.string.help_a8,
        R.string.help_q_modes to R.string.help_a_modes,
    )
    val context = LocalContext.current
    PageFrame(stringResource(R.string.settings_help), onBack) {
        // One card per question, like the pages of Protection and Help with an urge: the question is the heading,
        // the answer is quieter, and the next question starts a new block instead of running on.
        items.forEach { (q, a) ->
            com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(bottom = 12.dp), padded = true) {
                Text(
                    stringResource(q),
                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                    color = RuwanoWhite,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                Text(stringResource(a), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
            }
        }
        // In child mode the child's own menu has no app page (it can stop Ruwano): a parent opens these instead.
        if (guardian) {
            Text(stringResource(R.string.help_ask_parent), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
            return@PageFrame
        }
        // Phone makers stop background apps to save battery; this opens Android's own page for Ruwano.
        FixButton(stringResource(R.string.help_battery_button)) {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(android.net.Uri.parse("package:" + context.packageName))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        // Android's own page for Ruwano's notices, where the one protection notice can be minimised.
        FixButton(stringResource(R.string.help_notice_button)) {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}
