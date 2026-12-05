package com.rcl.androidstreamcontrol.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import com.rcl.androidstreamcontrol.utils.WellnessStore

class MindAnchorActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        supportActionBar?.title = "Mind Anchor"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true // Required for LocalStorage
        settings.mediaPlaybackRequiresUserGesture = false
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        webView.clearCache(true)

        // Expose Android bridge for shared moods, thoughts, worries, and breathing haptics
        webView.addJavascriptInterface(AndroidBridge(this), "Android")

        val openGroundingImmediately = intent.getBooleanExtra("open_grounding", false)
        val defaultBreathMode = getSharedPreferences("CompanionSettings", Context.MODE_PRIVATE)
            .getString("default_breathing_mode", "box") ?: "box"
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val safeMode = if (defaultBreathMode == "478") "478" else "box"
                view?.evaluateJavascript(
                    "document.querySelector('.breath-mode-btn[data-pattern=\"$safeMode\"]')?.click();",
                    null
                )
                if (openGroundingImmediately) {
                    view?.evaluateJavascript("if (window.openGrounding) window.openGrounding();", null)
                }
            }
        }
        webView.webChromeClient = WebChromeClient()

        webView.loadUrl("file:///android_asset/mind-anchor/index.html")
    }

    override fun onDestroy() {
        webView.evaluateJavascript("if (window.stopAmbientSound) window.stopAmbientSound();", null)
        super.onDestroy()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /** JavaScript interface bridging the Mind Anchor WebView and native SharedPreferences */
    inner class AndroidBridge(private val context: Context) {
        @JavascriptInterface
        fun savePreference(key: String, value: String) {
            context.getSharedPreferences("MindAnchorPrefs", Context.MODE_PRIVATE)
                .edit()
                .putString(key, value)
                .apply()
        }

        @JavascriptInterface
        fun getPreference(key: String, defaultValue: String): String {
            return context.getSharedPreferences("MindAnchorPrefs", Context.MODE_PRIVATE)
                .getString(key, defaultValue) ?: defaultValue
        }

        @JavascriptInterface
        fun logMood(emoji: String, label: String) {
            val current = WellnessStore.getTodayMoodEntry(context)
            WellnessStore.logTodayMood(context, emoji, label, current.tags)
        }

        @JavascriptInterface
        fun vibrateTick() {
            webView.post {
                webView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            }
        }
    }
}
