package com.pulsedesk.monitor

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView
    private var server: LocalDashboardServer? = null
    private var metrics: PhoneMetrics? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        webView = findViewById(R.id.webView)
        val progress = findViewById<ProgressBar>(R.id.progress)
        val status = findViewById<TextView>(R.id.statusText)
        webView.setBackgroundColor(0xFF071114.toInt())
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadsImagesAutomatically = true
            useWideViewPort = true
            loadWithOverviewMode = false
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            textZoom = 100
            cacheMode = WebSettings.LOAD_NO_CACHE
            mediaPlaybackRequiresUserGesture = false
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                progress.visibility = View.GONE
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (request.isForMainFrame) {
                    status.visibility = View.VISIBLE
                    status.text = "The phone dashboard could not open. Close PulseDesk and open it again."
                }
            }
        }
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (webView.canGoBack()) {
                        webView.goBack()
                    } else {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            },
        )
        findViewById<Button>(R.id.grantUsage).setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        try {
            val phoneMetrics = PhoneMetrics(this)
            metrics = phoneMetrics
            val dashboard = LocalDashboardServer(assets, phoneMetrics)
            val url = dashboard.start()
            server = dashboard
            webView.loadUrl(url)
            refreshUsageBanner()
        } catch (err: Exception) {
            progress.visibility = View.GONE
            status.visibility = View.VISIBLE
            status.text = err.message ?: "Could not start the phone dashboard."
        }
    }

    override fun onResume() {
        super.onResume()
        refreshUsageBanner()
    }

    private fun refreshUsageBanner() {
        val banner = findViewById<View>(R.id.usageBanner)
        val needsAccess = metrics?.hasUsageAccess() == false
        banner.visibility = if (needsAccess) View.VISIBLE else View.GONE
    }

    override fun onDestroy() {
        server?.stop()
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }
}
