package com.ruwano.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppListModel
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

/** @param homeSignal changes whenever the system sends a Home intent; the launcher then returns to its home page. */
@Composable
fun LauncherApp(homeSignal: Int) {
    MaterialTheme(colorScheme = darkColorScheme(background = Color.Black, surface = Color.Black)) {
        val context = LocalContext.current
        var screen by remember { mutableStateOf(Screen.Home) }
        var apps by remember { mutableStateOf(emptyList<AppInfo>()) }
        var reload by remember { mutableIntStateOf(0) }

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

        BackHandler(enabled = screen == Screen.List) { screen = Screen.Home }

        Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            when (screen) {
                Screen.Home -> HomeScreen(onOpenList = { screen = Screen.List })
                Screen.List -> AppListScreen(apps)
            }
        }
    }
}

@Composable
private fun HomeScreen(onOpenList: () -> Unit) {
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
        Column(Modifier.padding(top = 46.dp)) {
            Text(time, fontSize = 78.sp, color = Color.White)
            Text(date, fontSize = 20.sp, color = Color.Gray)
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
