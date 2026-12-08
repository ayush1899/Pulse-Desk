package com.pulsedesk.monitor

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView
    private lateinit var connectPanel: View
    private lateinit var addressInput: EditText
    private lateinit var statusText: TextView
    private lateinit var progress: ProgressBar
    private lateinit var openButton: Button
    private val io = Executors.newSingleThreadExecutor()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        connectPanel = findViewById(R.id.connectPanel)
        addressInput = findViewById(R.id.addressInput)
        statusText = findViewById(R.id.statusText)
        progress = findViewById(R.id.progress)
        openButton = findViewById(R.id.openButton)

        val saved = prefs().getString(KEY_URL, "").orEmpty()
        if (saved.isNotBlank()) {
            addressInput.setText(displayAddress(saved))
        }

        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.loadsImagesAutomatically = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        webView.setBackgroundColor(0xFF071114.toInt())

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                progress.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                progress.visibility = View.GONE
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (request.isForMainFrame) {
                    showConnect(
                        "The dashboard stopped loading. Keep PulseDesk-Phone running on the PC and stay on the same Wi-Fi.",
                    )
                }
            }
        }

        openButton.setOnClickListener { connect() }
        findViewById<Button>(R.id.changeServer).setOnClickListener {
            webView.stopLoading()
            showConnect("Enter the address printed by PulseDesk-Phone.bat on your PC.")
        }
        addressInput.setOnEditorActionListener { _, actionId, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_GO || enter) {
                connect()
                true
            } else {
                false
            }
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (webView.visibility == View.VISIBLE && webView.canGoBack()) {
                        webView.goBack()
                    } else if (webView.visibility == View.VISIBLE) {
                        showConnect("Enter the address printed by PulseDesk-Phone.bat on your PC.")
                    } else {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            },
        )

        if (saved.isNotBlank()) {
            connect()
        }
    }

    private fun connect() {
        val base = normalize(addressInput.text.toString())
        if (base == null) {
            statusText.text = "Enter the PC address, for example 192.168.1.20"
            return
        }
        hideKeyboard()
        statusText.text = "Checking $base …"
        openButton.isEnabled = false
        io.execute {
            val reachable = probe(base)
            runOnUiThread {
                openButton.isEnabled = true
                if (isFinishing) return@runOnUiThread
                if (reachable) {
                    prefs().edit().putString(KEY_URL, base).apply()
                    addressInput.setText(displayAddress(base))
                    loadDashboard(base)
                } else {
                    showConnect(
                        "Could not reach $base. Run PulseDesk-Phone.bat on the PC, use the same Wi-Fi, and enter the address it prints.",
                    )
                }
            }
        }
    }

    private fun loadDashboard(base: String) {
        connectPanel.visibility = View.GONE
        webView.visibility = View.VISIBLE
        progress.visibility = View.VISIBLE
        webView.loadUrl(base)
    }

    private fun showConnect(message: String) {
        progress.visibility = View.GONE
        webView.visibility = View.GONE
        connectPanel.visibility = View.VISIBLE
        statusText.text = message
    }

    private fun probe(base: String): Boolean {
        return try {
            val connection = URI(base.trimEnd('/') + "/api/health").toURL().openConnection() as HttpURLConnection
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = true
            val code = connection.responseCode
            connection.disconnect()
            code in 200..299
        } catch (_: Exception) {
            false
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(addressInput.windowToken, 0)
    }

    private fun prefs() = getSharedPreferences(PREFS, MODE_PRIVATE)

    override fun onDestroy() {
        io.shutdownNow()
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }

    companion object {
        private const val PREFS = "pulsedesk"
        private const val KEY_URL = "server_url"

        fun normalize(raw: String): String? {
            var value = raw.trim()
            if (value.isEmpty()) return null
            if (!value.startsWith("http://") && !value.startsWith("https://")) {
                value = "http://$value"
            }
            val uri = try {
                URI(value)
            } catch (_: Exception) {
                return null
            }
            val host = uri.host ?: return null
            if (host.isBlank()) return null
            val scheme = uri.scheme ?: "http"
            val port = if (uri.port == -1) 8000 else uri.port
            return "$scheme://$host:$port/"
        }

        fun displayAddress(base: String): String {
            return base.removePrefix("http://").removeSuffix("/")
        }
    }
}
