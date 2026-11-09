package com.ruwano.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.ruwano.launcher.core.BrowserRules
import com.ruwano.launcher.data.TAG
import java.io.ByteArrayInputStream
import java.util.Locale

/** Persisted settings of the Ruwano browser. */
object BrowserStore {
    private const val FILE = "ruwano_browser"
    private const val NOTE = "note"

    fun note(context: Context): String =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(NOTE, "").orEmpty()

    fun setNote(context: Context, note: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(NOTE, note.trim().take(BrowserRules.MAX_NOTE)).apply()
    }
}

/**
 * The Ruwano browser (brief 8.2): no incognito, no history, no saved form data, ad hosts silenced, and every
 * image concealed until a model judges it safe. No blur model ships yet, so images stay concealed: that is the
 * fail-closed behaviour the brief asks for, and the Help page says so.
 */
class BrowserActivity : ComponentActivity() {
    private lateinit var web: WebView
    private lateinit var address: EditText

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        address = EditText(this).apply {
            hint = getString(R.string.browser_hint)
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(17, 17, 17))
            setSingleLine()
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setPadding(32, 24, 32, 24)
            // No suggestions, learning or autofill: nothing about what is typed is kept.
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            setOnEditorActionListener { _, action, event ->
                if (action == EditorInfo.IME_ACTION_GO || event?.keyCode == KeyEvent.KEYCODE_ENTER) {
                    go(text.toString())
                    true
                } else {
                    false
                }
            }
        }
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.setSupportMultipleWindows(false)
            setBackgroundColor(Color.BLACK)
            webViewClient = client
        }
        val close = Button(this).apply {
            text = getString(R.string.browser_close)
            setOnClickListener { finish() }
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(address, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(close)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(bar)
            addView(web, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (web.canGoBack()) web.goBack() else finish()
                }
            },
        )

        val start = intent?.dataString
        if (start != null) go(start)
    }

    private fun go(input: String) {
        val url = BrowserRules.toUrl(input) ?: return
        address.setText(url)
        web.loadUrl(url)
    }

    private fun conceal(view: WebView) {
        val css = BrowserRules.CONCEAL_CSS
        view.evaluateJavascript(
            "(function(){if(document.getElementById('ruwano-conceal'))return;" +
                "var s=document.createElement('style');s.id='ruwano-conceal';s.textContent=\"$css\";" +
                "(document.head||document.documentElement).appendChild(s);})();",
            null,
        )
    }

    private val client = object : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
            if (BrowserRules.isAdHost(request.url.host)) {
                WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            } else {
                null
            }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val scheme = request.url.scheme?.lowercase()
            return scheme != "http" && scheme != "https" // other schemes (intent:, market:) are never opened
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            conceal(view)
            if (url != null && !url.startsWith("data:")) address.setText(url)
        }

        override fun onPageCommitVisible(view: WebView, url: String?) = conceal(view)

        override fun onPageFinished(view: WebView, url: String?) = conceal(view)

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame || error.errorCode != ERROR_HOST_LOOKUP) return
            // A Closed site answers "no such name": show the calm filter page, with the guardian's note.
            val rtl = Locale.getDefault().language == "ar"
            val html = BrowserRules.filterPage(
                getString(R.string.filter_title),
                getString(R.string.filter_body),
                BrowserStore.note(this@BrowserActivity),
                rtl,
            )
            view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
        }
    }

    override fun onDestroy() {
        // No history: nothing about the visit survives it.
        try {
            web.clearHistory()
            web.clearCache(true)
            web.clearFormData()
            web.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "WebView cleanup error", e)
        }
        super.onDestroy()
    }
}
