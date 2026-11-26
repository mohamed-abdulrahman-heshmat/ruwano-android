package com.ruwano.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.ruwano.launcher.data.browser.ImageFilter
import com.ruwano.launcher.data.browser.SafeWebClient
import com.ruwano.launcher.data.screen.CoverSettingsStore
import com.ruwano.launcher.ui.RuwanoSurface
import com.ruwano.launcher.ui.RuwanoTheme
import com.ruwano.launcher.ui.blackSystemBars

/**
 * The safe browser: a browser inside Ruwano whose pictures come covered. The cover is put on the faces of each
 * picture before the page gets it ([ImageFilter]), so it is part of the picture: it does not slide when the page
 * scrolls and does not trail behind it. It follows the choices of "Cover people on screen" (whose pictures, how the
 * cover looks). Videos are not covered here.
 */
class SafeBrowserActivity : ComponentActivity() {
    private lateinit var filter: ImageFilter
    private var web: WebView? = null

    // Latin digits in every language (see LatinDigits).
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(com.ruwano.launcher.data.LatinDigitsContext.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        blackSystemBars()
        filter = ImageFilter(applicationContext)
        val settings = CoverSettingsStore.loaded(applicationContext)
        val start = intent?.dataString ?: HOME
        setContent {
            RuwanoTheme {
                var address by remember { mutableStateOf(start) }
                var loading by remember { mutableStateOf(false) }
                var canBack by remember { mutableStateOf(false) }
                BackHandler(enabled = canBack) { web?.goBack() }
                Column(Modifier.fillMaxSize().background(RuwanoSurface).systemBarsPadding()) {
                    BarRow(address, { address = it }, onGo = { go(it) }, onBack = { if (canBack) web?.goBack() else finish() }, onReload = { web?.reload() })
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth()) else Column(Modifier.heightIn(min = 4.dp)) {}
                    val context = LocalContext.current
                    AndroidView(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        factory = {
                            makeWeb(context, SafeWebClient(filter, { settings.value }, { url, _ ->
                                address = url
                                canBack = web?.canGoBack() == true
                            }, { loading = it })).also { w ->
                                web = w
                                w.loadUrl(start)
                            }
                        },
                        update = { canBack = it.canGoBack() },
                    )
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun makeWeb(context: Context, client: SafeWebClient): WebView = WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        client.agent = settings.userAgentString
        webViewClient = client
        webChromeClient = WebChromeClient()
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.setSupportMultipleWindows(false)
        settings.mediaPlaybackRequiresUserGesture = true
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
    }

    private fun go(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val url = when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            t.contains(' ') || !t.contains('.') -> SEARCH + java.net.URLEncoder.encode(t, "UTF-8")
            else -> "https://$t"
        }
        web?.loadUrl(url)
    }

    override fun onDestroy() {
        web?.let { (it.parent as? ViewGroup)?.removeView(it) }
        web?.destroy()
        web = null
        filter.close()
        super.onDestroy()
    }

    companion object {
        private const val HOME = "https://www.google.com"
        private const val SEARCH = "https://www.google.com/search?q="

        fun open(context: Context) {
            context.startActivity(Intent(context, SafeBrowserActivity::class.java))
        }
    }
}

@androidx.compose.runtime.Composable
private fun BarRow(address: String, onAddress: (String) -> Unit, onGo: (String) -> Unit, onBack: () -> Unit, onReload: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.safe_browser_back)) }
        OutlinedTextField(
            value = address,
            onValueChange = onAddress,
            modifier = Modifier.weight(1f),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            placeholder = { Text(stringResource(R.string.safe_browser_hint), style = MaterialTheme.typography.bodyMedium) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onGo(address) }),
        )
        TextButton(onClick = onReload) { Text(stringResource(R.string.safe_browser_reload)) }
    }
}
