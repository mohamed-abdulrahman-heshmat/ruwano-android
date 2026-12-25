package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ruwano.launcher.R
import com.ruwano.launcher.ui.RuwanoSpace12
import com.ruwano.launcher.ui.RuwanoSpace16
import com.ruwano.launcher.ui.RuwanoSpace24
import com.ruwano.launcher.ui.RuwanoSpace4
import com.ruwano.launcher.ui.RuwanoSpace8
import com.ruwano.launcher.ui.RuwanoTextPrimary
import com.ruwano.launcher.ui.RuwanoTextSecondary
import kotlinx.coroutines.launch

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
        // The theme's roles (DESIGN.md, Typography): the intro is body text in white, each part a section title, so a
        // heading differs from its text by weight as well as size, as on every other page.
        Text(stringResource(R.string.privacy_intro), style = MaterialTheme.typography.bodyLarge, color = RuwanoTextPrimary)
        sections.forEach { (heading, body) ->
            PartTitle(stringResource(heading))
            Text(stringResource(body), style = MaterialTheme.typography.bodyLarge, color = RuwanoTextSecondary)
        }
        Text(
            stringResource(R.string.privacy_updated),
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoTextSecondary,
            modifier = Modifier.padding(top = RuwanoSpace24),
        )
        OpenSourceSection()
    }
}

/** The title of one part of a page that is read from top to bottom. */
@Composable
private fun PartTitle(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleLarge,
    color = RuwanoTextPrimary,
    modifier = Modifier.padding(top = RuwanoSpace24, bottom = RuwanoSpace8).semantics { heading() },
)

/**
 * The open-source parts inside the app and their licenses (audit D2): the MIT, Apache, CC BY and OFL terms ask for
 * the notices to travel with the app. The full texts shipped with the models and the font are shown on request.
 */
@Composable
private fun OpenSourceSection() {
    val context = LocalContext.current
    var full by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    PartTitle(stringResource(R.string.licenses_title))
    Text(stringResource(R.string.licenses_body), style = MaterialTheme.typography.bodyLarge, color = RuwanoTextSecondary)
    // Names and license names stay in English in every language: they are the parts' own names.
    Text(
        OPEN_SOURCE_PARTS,
        style = MaterialTheme.typography.bodyMedium,
        color = RuwanoTextSecondary,
        modifier = Modifier.padding(top = RuwanoSpace8),
    )
    com.ruwano.launcher.ui.SmallButton(
        stringResource(if (full) R.string.licenses_hide else R.string.licenses_show),
        { full = !full },
        Modifier.padding(vertical = RuwanoSpace12),
    )
    if (full) {
        // Read off the main thread: the license files are long.
        val texts by androidx.compose.runtime.produceState("") {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                LICENSE_FILES.joinToString("\n\n") { f ->
                    runCatching { context.assets.open(f).bufferedReader().use { it.readText() } }.getOrDefault("")
                }
            }
        }
        Text(texts, style = MaterialTheme.typography.bodySmall, color = RuwanoTextSecondary, modifier = Modifier.padding(bottom = RuwanoSpace16))
    }
}

private const val OPEN_SOURCE_PARTS =
    "• Android Jetpack (AndroidX, Compose, WorkManager), Kotlin, kotlinx.coroutines: Apache License 2.0\n" +
        "• MediaPipe Tasks Vision and its face and person models: Apache License 2.0\n" +
        "• LiteRT (TensorFlow Lite): Apache License 2.0\n" +
        "• ONNX Runtime: MIT License\n" +
        "• Guava: Apache License 2.0; Protocol Buffers: BSD 3-Clause License\n" +
        "• YuNet face detector (Shiqi Yu): MIT License\n" +
        "• NSFW image model (Infinite Red): MIT License\n" +
        "• People judge: TinyCLIP (Microsoft): MIT License; trained further by the Ruwano authors on FairFace " +
        "(Karkkainen and Joo, 2021, CC BY 4.0) and Open Images with its MIAP labels (Google, CC BY 2.0 and 4.0)\n" +
        "• Face judge: MobileNetV3 by Ross Wightman and the pytorch-image-models authors (Apache License 2.0), " +
        "trained by the Ruwano authors on FairFace\n" +
        "• IBM Plex Sans Arabic font: SIL Open Font License 1.1\n" +
        "Apache License 2.0: https://www.apache.org/licenses/LICENSE-2.0"

private val LICENSE_FILES = listOf(
    "models/face_detector_yunet.LICENSE.txt",
    "models/adult_detector.LICENSE.txt",
    "models/people_judge.LICENSE.txt",
    "models/face_judge.LICENSE.txt",
    "IBMPlexSansArabic-OFL.txt",
)

/** "Just for today" as a quick settings button, one swipe away in any app. Android 13 and later can add it on a tap. */
@Composable
private fun rememberTileAction(): HelpAction? {
    val context = LocalContext.current
    if (android.os.Build.VERSION.SDK_INT < 33) return null
    val label = stringResource(R.string.settings_support)
    return HelpAction(R.string.help_tile_button) {
        runCatching {
            context.getSystemService(android.app.StatusBarManager::class.java)?.requestAddTileService(
                android.content.ComponentName(context, com.ruwano.launcher.data.SupportTileService::class.java),
                label,
                android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_tile_support),
                context.mainExecutor,
            ) {}
        }
    }
}

@Composable
fun HelpPage(onBack: () -> Unit, guardian: Boolean = false) {
    val context = LocalContext.current
    fun open(intent: android.content.Intent) {
        // A phone without that Android page: said, as on Protection, instead of a tap that does nothing.
        runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
            android.widget.Toast.makeText(context, R.string.screen_not_available, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    // Phone makers stop background apps to save battery; this opens Android's own page for Ruwano.
    val appInfo = HelpAction(R.string.help_battery_button) {
        open(
            android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(android.net.Uri.parse("package:" + context.packageName)),
        )
    }
    // Android's own page for Ruwano's notices, where the one protection notice can be minimised.
    val notices = HelpAction(R.string.help_notice_button) {
        open(
            android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }
    // Each button sits in the card of the answer that sends you to it ("below"): at the end of the page, two equal
    // buttons stood apart from both answers and read as the page's main actions (owner's review, 2026-12-03).
    // In child mode the child's own menu has no app page (it can stop Ruwano): a parent opens these instead.
    val items = listOf(
        // First: the one answer that is needed in a hurry.
        Triple(R.string.help_q_urge, R.string.help_a_urge, rememberTileAction()),
        Triple(R.string.help_q1, R.string.help_a1, null),
        Triple(R.string.help_q2, R.string.help_a2, null),
        Triple(R.string.help_q3, R.string.help_a3, null),
        Triple(R.string.help_q4, R.string.help_a4, null),
        Triple(R.string.help_q5, R.string.help_a5, null),
        Triple(R.string.help_q6, R.string.help_a6, null),
        Triple(R.string.help_q7, R.string.help_a7, appInfo.takeUnless { guardian }),
        Triple(R.string.help_q8, R.string.help_a8, notices.takeUnless { guardian }),
        Triple(R.string.help_q_modes, R.string.help_a_modes, null),
    )
    // Open questions, by their place in the list. The hard moment is open from the start; ten open answers under each
    // other hid the one that was looked for (owner, 2026-12-23).
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(listOf(0)) }
    PageFrame(stringResource(R.string.settings_help), onBack) {
        // One card per question: the question is the heading and opens its answer, which is quieter.
        items.forEachIndexed { i, (q, a, action) ->
            val shown = i in open
            com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(bottom = RuwanoSpace12)) {
                ExpandRow(stringResource(q), shown, heading = true) { open = if (shown) open - i else open + i }
                if (shown) {
                    val inset = com.ruwano.launcher.ui.LocalRowInset.current
                    // With the 4dp of the card itself, as far from its lower edge as from its sides.
                    androidx.compose.foundation.layout.Column(Modifier.padding(start = inset, end = inset, bottom = inset - RuwanoSpace4)) {
                        Text(stringResource(a), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
                        if (action != null) {
                            com.ruwano.launcher.ui.TonalButton(stringResource(action.label), action.onClick, Modifier.padding(top = RuwanoSpace12))
                        }
                    }
                }
            }
        }
        SupportReportCard()
        if (guardian) {
            Text(stringResource(R.string.help_ask_parent), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
        }
    }
}

/**
 * "Copy report" (owner's decision, 2026-12-04, from the Windows version): Ruwano's own reading of its state, copied
 * to paste for whoever helps. States and counts only: no apps, no sites, no PIN, and nothing is sent. Read when the
 * button is pressed, off the main thread.
 */
@Composable
private fun SupportReportCard() {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var copied by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Boolean?>(null) }
    com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(bottom = RuwanoSpace12), padded = true) {
        Text(
            stringResource(R.string.report_title),
            style = MaterialTheme.typography.titleMedium,
            color = RuwanoTextPrimary,
            modifier = Modifier.padding(bottom = RuwanoSpace8).semantics { heading() },
        )
        Text(stringResource(R.string.report_body), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
        com.ruwano.launcher.ui.TonalButton(
            stringResource(R.string.report_copy),
            {
                scope.launch {
                    // The catch is inside withContext, so it catches a failed read only: leaving the page while the
                    // report is read ends this coroutine, instead of the cancellation being taken for a failed read.
                    val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { com.ruwano.launcher.data.SupportReportFacts.text(context) }.getOrNull()
                    }
                    copied = text != null && runCatching {
                        val clipboard = checkNotNull(context.getSystemService(android.content.ClipboardManager::class.java))
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Ruwano", text))
                    }.isSuccess
                }
            },
            Modifier.padding(top = RuwanoSpace12),
        )
        copied?.let { ok ->
            com.ruwano.launcher.ui.StatusNote(
                stringResource(if (ok) R.string.report_copied else R.string.report_failed),
                if (ok) com.ruwano.launcher.ui.StatusKind.Works else com.ruwano.launcher.ui.StatusKind.Problem,
                Modifier.padding(top = RuwanoSpace8),
            )
        }
    }
}

/** A button under one help answer: the Android page that answer sends you to. */
private class HelpAction(val label: Int, val onClick: () -> Unit)
