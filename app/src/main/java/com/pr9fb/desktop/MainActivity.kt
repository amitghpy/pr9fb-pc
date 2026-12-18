package com.pr9fb.desktop

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var btnEnterCookie: TextView
    private lateinit var btnClearData: TextView
    private lateinit var btnFastToggle: TextView
    private lateinit var btnHome: TextView
    private lateinit var etUrl: EditText
    private lateinit var btnGo: TextView
    private lateinit var btnReload: TextView
    private lateinit var prefs: SharedPreferences

    private var isFastMode = true

    companion object {
        // Firefox Windows 10 Desktop UA bypasses Chromium mobile client-hints redirect on FB
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"

        // ?m2w forces Facebook server to switch session from mobile to full desktop web
        private const val TARGET_URL = "https://web.facebook.com/pages?m2w"

        private val DESKTOP_FR_HEADERS = mapOf(
            "Accept-Language" to "fr-FR,fr;q=0.9",
            "User-Agent" to DESKTOP_UA
        )

        private val BLOCKED_EXTENSIONS = listOf(
            ".mp4", ".webm", ".m3u8", ".mp3", ".wav", ".ogg",
            ".woff", ".woff2", ".ttf", ".otf",
            ".jpg", ".jpeg", ".png", ".webp", ".gif", ".ico", ".svg"
        )
        private val BLOCKED_KEYWORDS = listOf(
            "/ajax/bz", "logging_client_events", "pixel.facebook",
            "video.", "doubleclick.net", "google-analytics.com"
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("pr9fb_desktop_prefs", Context.MODE_PRIVATE)
        isFastMode = prefs.getBoolean("fast_mode", true)

        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)
        btnEnterCookie = findViewById(R.id.btnEnterCookie)
        btnClearData = findViewById(R.id.btnClearData)
        btnFastToggle = findViewById(R.id.btnFastToggle)
        btnHome = findViewById(R.id.btnHome)
        etUrl = findViewById(R.id.etUrl)
        btnGo = findViewById(R.id.btnGo)
        btnReload = findViewById(R.id.btnReload)

        updateFastButtonUi()
        setupDesktopWebView()
        setupListeners()
        enforceDesktopFrenchCookies()

        loadDesktopUrl(TARGET_URL)
    }

    private fun enforceDesktopFrenchCookies() {
        val cm = CookieManager.getInstance()
        val domains = listOf("https://web.facebook.com", "https://www.facebook.com", "https://m.facebook.com")
        for (d in domains) {
            cm.setCookie(d, "locale=fr_FR; Domain=.facebook.com; Path=/; Secure")
            cm.setCookie(d, "wd=1366x768; Domain=.facebook.com; Path=/; Secure")
            cm.setCookie(d, "m_pixel_ratio=; Domain=.facebook.com; Path=/; Max-Age=0")
        }
        cm.flush()
    }

    private fun loadDesktopUrl(url: String) {
        var finalUrl = url
        if (finalUrl.contains("://m.facebook.com")) {
            finalUrl = finalUrl.replace("://m.facebook.com", "://web.facebook.com")
        }
        etUrl.setText(finalUrl)
        webView.loadUrl(finalUrl, DESKTOP_FR_HEADERS)
    }

    private fun applySpeedSettings() {
        webView.settings.apply {
            loadsImagesAutomatically = !isFastMode
            blockNetworkImage = isFastMode
        }
    }

    private fun updateFastButtonUi() {
        if (isFastMode) {
            btnFastToggle.text = "Fast: ON"
            btnFastToggle.setTextColor(Color.parseColor("#10B981"))
        } else {
            btnFastToggle.text = "Fast: OFF"
            btnFastToggle.setTextColor(Color.parseColor("#9CA3AF"))
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupDesktopWebView() {
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            userAgentString = DESKTOP_UA
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            setGeolocationEnabled(false)
            allowFileAccess = false
            allowContentAccess = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
        }
        applySpeedSettings()

        // Force non-mobile Windows metadata if supported by WebView
        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            val meta = UserAgentMetadata.Builder()
                .setMobile(false)
                .setPlatform("Windows")
                .setPlatformVersion("10.0.0")
                .setArchitecture("x86")
                .setBitness(UserAgentMetadata.BITNESS_64)
                .setModel("")
                .build()
            WebSettingsCompat.setUserAgentMetadata(webView.settings, meta)
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress < 100) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = newProgress
                } else {
                    progressBar.visibility = View.GONE
                }
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                if (url.contains("://m.facebook.com")) {
                    var desktopUrl = url.replace("://m.facebook.com", "://web.facebook.com")
                    if (!desktopUrl.contains("m2w")) {
                        desktopUrl += if (desktopUrl.contains("?")) "&m2w" else "?m2w"
                    }
                    loadDesktopUrl(desktopUrl)
                    return true
                }
                return false
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (isFastMode && request != null) {
                    val url = request.url.toString().lowercase()
                    val cleanPath = url.substringBefore("?")
                    val isBlockedExt = BLOCKED_EXTENSIONS.any { cleanPath.endsWith(it) }
                    val isBlockedKey = BLOCKED_KEYWORDS.any { url.contains(it) }
                    if (isBlockedExt || isBlockedKey) {
                        return WebResourceResponse(
                            "text/plain",
                            "utf-8",
                            ByteArrayInputStream(ByteArray(0))
                        )
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (!url.isNullOrBlank() && !etUrl.hasFocus()) {
                    etUrl.setText(url)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (!url.isNullOrBlank() && !etUrl.hasFocus()) {
                    etUrl.setText(url)
                }
            }
        }
    }

    private fun setupListeners() {
        btnEnterCookie.setOnClickListener { showCookieDialog() }
        btnClearData.setOnClickListener { clearAllBrowserData() }

        btnFastToggle.setOnClickListener {
            isFastMode = !isFastMode
            prefs.edit().putBoolean("fast_mode", isFastMode).apply()
            updateFastButtonUi()
            applySpeedSettings()
            toast(if (isFastMode) "Fast Mode ON" else "Full Media ON")
            if (!webView.url.isNullOrBlank() && webView.url != "about:blank") {
                webView.reload()
            }
        }

        btnHome.setOnClickListener {
            loadDesktopUrl(TARGET_URL)
        }

        btnReload.setOnClickListener {
            val current = webView.url
            if (current.isNullOrBlank() || current == "about:blank") {
                loadDesktopUrl(TARGET_URL)
            } else {
                loadDesktopUrl(current)
            }
        }

        btnGo.setOnClickListener { navigateFromSearchBar() }

        etUrl.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                navigateFromSearchBar()
                true
            } else {
                false
            }
        }
    }

    private fun navigateFromSearchBar() {
        val raw = etUrl.text.toString().trim()
        if (raw.isEmpty()) return

        hideKeyboard()
        etUrl.clearFocus()

        val target = when {
            raw.startsWith("http://", true) || raw.startsWith("https://", true) -> raw
            raw.contains(".") && !raw.contains(" ") -> "https://$raw"
            else -> "https://www.google.com/search?hl=fr&q=${android.net.Uri.encode(raw)}"
        }
        loadDesktopUrl(target)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etUrl.windowToken, 0)
    }

    private fun showCookieDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_cookie, null)
        val etCookie = view.findViewById<EditText>(R.id.etCookieInput)
        val btnPaste = view.findViewById<TextView>(R.id.btnPasteCookie)
        val btnInject = view.findViewById<TextView>(R.id.btnInjectAndGo)

        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        btnPaste.setOnClickListener {
            val clip = getClipboardText()
            if (clip.isNotBlank()) {
                etCookie.setText(clip.trim())
                etCookie.setSelection(etCookie.text.length)
            } else {
                toast("Clipboard empty")
            }
        }

        btnInject.setOnClickListener {
            val raw = etCookie.text.toString().trim()
            if (raw.isEmpty()) {
                toast("Paste cookie first!")
                return@setOnClickListener
            }
            dialog.dismiss()
            injectCookiesAndGo(raw)
        }

        dialog.show()
    }

    private fun injectCookiesAndGo(rawCookieStr: String) {
        val cleaned = rawCookieStr
            .removePrefix("Cookie:")
            .removePrefix("cookie:")
            .replace("\n", "")
            .replace("\r", "")
            .trim()

        val cm = CookieManager.getInstance()
        cm.removeAllCookies {
            val domains = listOf(
                "https://web.facebook.com",
                "https://www.facebook.com",
                "https://m.facebook.com"
            )

            var count = 0
            for (pair in cleaned.split(";")) {
                val trimmed = pair.trim()
                val idx = trimmed.indexOf('=')
                if (idx <= 0) continue
                val key = trimmed.substring(0, idx).trim()
                val value = trimmed.substring(idx + 1).trim()
                if (key.isEmpty()) continue
                if (key.equals("locale", ignoreCase = true)) continue
                if (key.equals("m_pixel_ratio", ignoreCase = true)) continue

                val cookieHeader = "$key=$value; Domain=.facebook.com; Path=/; Secure"
                for (url in domains) {
                    cm.setCookie(url, cookieHeader)
                }
                count++
            }

            enforceDesktopFrenchCookies()

            runOnUiThread {
                if (count > 0) {
                    toast("Injected $count cookies (FR PC)")
                    webView.postDelayed({ loadDesktopUrl(TARGET_URL) }, 300)
                } else {
                    toast("Invalid cookie format!")
                }
            }
        }
    }

    private fun clearAllBrowserData() {
        webView.stopLoading()
        val cm = CookieManager.getInstance()
        cm.removeAllCookies {
            cm.flush()
            runOnUiThread {
                WebStorage.getInstance().deleteAllData()
                webView.clearCache(true)
                webView.clearHistory()
                webView.clearFormData()
                enforceDesktopFrenchCookies()
                webView.loadUrl("about:blank")
                etUrl.setText("")
                toast("Data Cleared!")
            }
        }
    }

    private fun getClipboardText(): String {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = clipboard.primaryClip
        if (clip != null && clip.itemCount > 0) {
            return clip.getItemAt(0).coerceToText(this).toString()
        }
        return ""
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
