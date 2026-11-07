package com.ruwano.launcher

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ruwano.launcher.core.AccessPolicy
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppListModel
import com.ruwano.launcher.core.AppRule
import com.ruwano.launcher.core.Decision
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.RemainingTime
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.UninstallGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val SWIPE_UP_DISTANCE = 64.dp // estimated; tune on a real device
private val Accent = Color(0xFF78CDAA)

private enum class Screen { Home, List }

/**
 * The launcher itself. The caller applies the theme.
 *
 * @param homeSignal changes whenever the system sends a Home intent; the launcher then returns to its home page.
 * @param mode decides which apps are shown: Guardian shows only essential apps, Self-lock shows all.
 */
@Composable
fun LauncherApp(
    homeSignal: Int,
    mode: Mode,
    removal: RemovalStatus,
    onOpenProtection: () -> Unit,
    onOpenFinish: () -> Unit,
    guard: UninstallGuard,
    onEnableGuard: () -> Unit,
) {
    val context = LocalContext.current
    var screen by remember { mutableStateOf(Screen.Home) }
    var apps by remember { mutableStateOf(emptyList<AppInfo>()) }
    var reload by remember { mutableIntStateOf(0) }
    var isHome by remember { mutableStateOf(true) }

    // Query the package manager off the main thread, and again whenever apps are installed or removed.
    LaunchedEffect(reload) {
        apps = withContext(Dispatchers.IO) { AppRepository.loadApps(context) }
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                reload++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    LaunchedEffect(homeSignal) { screen = Screen.Home }
    // Re-check on every Home press and every screen change: the person may have just changed the default.
    LaunchedEffect(homeSignal, screen) {
        isHome = withContext(Dispatchers.IO) { AppRepository.isDefaultHome(context) }
    }

    // Brief D-06/D-19: Guardian mode shows only essentials until the allowlist exists; Self-lock shows everything.
    // gateHealthy = true is a stub until the DNS filter exists (brief D-09); essentials ignore the gate anyway.
    val visible = remember(apps, mode) {
        val now = SystemClock.elapsedRealtime()
        apps.filter { app ->
            val rule = AppRule(packageName = app.packageName, essential = app.essential)
            AccessPolicy.decide(mode, rule, gateHealthy = true, nowMs = now) == Decision.Open
        }
    }

    BackHandler(enabled = screen == Screen.List) { screen = Screen.Home }

    Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        when (screen) {
            Screen.Home -> HomeScreen(
                showHomeNotice = !isHome,
                removal = removal,
                onOpenList = { screen = Screen.List },
                onOpenProtection = onOpenProtection,
                onOpenFinish = onOpenFinish,
                guard = guard,
                onEnableGuard = onEnableGuard,
            )
            Screen.List -> AppListScreen(visible)
        }
    }
}

@Composable
private fun HomeScreen(
    showHomeNotice: Boolean,
    removal: RemovalStatus,
    onOpenList: () -> Unit,
    onOpenProtection: () -> Unit,
    onOpenFinish: () -> Unit,
    guard: UninstallGuard,
    onEnableGuard: () -> Unit,
) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000)
        }
    }
    val locale = Locale.getDefault()
    val time = now.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
    val date = now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))

    val thresholdPx = with(LocalDensity.current) { SWIPE_UP_DISTANCE.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    Column(
        Modifier
            .fillMaxSize()
            .pointerInput(thresholdPx) {
                detectVerticalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = { if (drag < -thresholdPx) onOpenList() },
                ) { _, dy -> drag += dy }
            }
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Long-press the clock to open Protection (Guardian mode asks for the PIN first).
        val protectionLabel = stringResource(R.string.open_protection)
        Column(
            Modifier
                .padding(top = 46.dp)
                .semantics { onLongClick(label = protectionLabel) { onOpenProtection(); true } }
                .pointerInput(Unit) { detectTapGestures(onLongPress = { onOpenProtection() }) },
        ) {
            Text(clockText(time), color = Color.White, maxLines = 1, softWrap = false)
            Text(date, fontSize = 20.sp, color = Color.Gray)
        }
        Column(Modifier.align(Alignment.CenterHorizontally)) {
            when (removal) {
                RemovalStatus.NotStarted -> Unit
                is RemovalStatus.Counting -> {
                    val t = RemainingTime.of(removal.remainingMs)
                    Text(
                        stringResource(R.string.banner_counting, t.hours, t.minutes),
                        color = Color(0xFFFFD27D),
                        fontSize = 15.sp,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clickable(onClick = onOpenProtection)
                            .padding(12.dp),
                    )
                }
                RemovalStatus.Eligible -> Text(
                    stringResource(R.string.banner_eligible),
                    color = Color(0xFFFFD27D),
                    fontSize = 15.sp,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clickable(onClick = onOpenFinish)
                        .padding(12.dp),
                )
            }
            if (guard == UninstallGuard.Off) {
                Text(
                    stringResource(R.string.banner_guard_off),
                    color = Color(0xFFFFD27D),
                    fontSize = 15.sp,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clickable(onClick = onEnableGuard)
                        .padding(12.dp),
                )
            }
            if (showHomeNotice) {
                Text(
                    stringResource(R.string.home_notice),
                    color = Color(0xFFFFD27D),
                    fontSize = 15.sp,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clickable { openHomeSettings(context) }
                        .padding(12.dp),
                )
            }
            Text(
                stringResource(R.string.all_apps) + " ▲",
                color = Accent,
                fontSize = 16.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clickable(onClick = onOpenList)
                    .padding(16.dp),
            )
        }
    }
}

/**
 * Big digits, small AM/PM marker, on one line. A 12-hour time such as "10:10 PM" at one large size is wider
 * than a phone screen and wrapped onto two overlapping lines. 24-hour times have no marker and stay large.
 */
private fun clockText(time: String): AnnotatedString = buildAnnotatedString {
    val split = time.indexOfLast { it == ' ' || it == '\u202F' || it == '\u00A0' }
    if (split > 0) {
        withStyle(SpanStyle(fontSize = 72.sp)) { append(time.substring(0, split)) }
        withStyle(SpanStyle(fontSize = 24.sp)) {
            append(" ")
            append(time.substring(split + 1))
        }
    } else {
        withStyle(SpanStyle(fontSize = 72.sp)) { append(time) }
    }
}

private fun openHomeSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        // No home-settings screen on this device; the notice stays visible.
    }
}

@Composable
private fun AppListScreen(apps: List<AppInfo>) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val shown = remember(query, apps) { AppListModel.search(apps, query) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.search_apps)) },
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF111111),
                unfocusedContainerColor = Color(0xFF111111),
            ),
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        )
        if (shown.isEmpty()) {
            Text(stringResource(R.string.no_apps_found), color = Color.Gray, modifier = Modifier.padding(top = 20.dp))
        }
        LazyColumn {
            items(shown, key = { it.packageName }) { app ->
                Text(
                    app.label,
                    fontSize = 23.sp,
                    color = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { AppRepository.launch(context, app) }
                        .padding(vertical = 10.dp),
                )
            }
        }
    }
}
