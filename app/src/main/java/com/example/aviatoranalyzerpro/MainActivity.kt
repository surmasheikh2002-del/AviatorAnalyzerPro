package com.example.aviatoranalyzerpro

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var address: EditText
    private lateinit var signal: TextView
    private lateinit var gameStatus: TextView
    private lateinit var sampleStatus: TextView
    private lateinit var browser: WebView
    private val handler = Handler(Looper.getMainLooper())
    private val completedRounds = mutableListOf<Double>()
    private var pageLoaded = false
    private var previousMultiplier: Double? = null
    private var lastRecordedCrash: Double? = null

    private val observer = object : Runnable {
        override fun run() {
            if (!pageLoaded || isFinishing || isDestroyed) return
            observeGame()
            handler.postDelayed(this, OBSERVATION_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        address = EditText(this).apply {
            hint = "Authorized game page (HTTPS)"
            setSingleLine(true)
            textSize = 14f
        }
        val open = Button(this).apply { text = "Open game" }
        signal = TextView(this).apply {
            text = SCREEN_NOT_DETECTED
            textSize = 24f
            setPadding(12, 12, 12, 8)
        }
        gameStatus = TextView(this).apply {
            text = "Open an authorized game page in this app."
            textSize = 15f
            setPadding(12, 4, 12, 4)
        }
        sampleStatus = TextView(this).apply {
            text = "Recent completed rounds: 0/$MINIMUM_SAMPLE"
            textSize = 13f
            setPadding(12, 4, 12, 8)
        }
        browser = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val url = request?.url ?: return true
                    if (url.scheme != "https") {
                        Toast.makeText(
                            this@MainActivity,
                            "Only HTTPS pages are supported.",
                            Toast.LENGTH_LONG
                        ).show()
                        return true
                    }
                    return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    pageLoaded = false
                    handler.removeCallbacks(observer)
                    completedRounds.clear()
                    previousMultiplier = null
                    lastRecordedCrash = null
                    signal.text = SCREEN_NOT_DETECTED
                    gameStatus.text = "Loading page; waiting for visible game data."
                    updateSampleStatus()
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    pageLoaded = true
                    handler.removeCallbacks(observer)
                    handler.post(observer)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        pageLoaded = false
                        handler.removeCallbacks(observer)
                        signal.text = SCREEN_NOT_DETECTED
                        gameStatus.text = "Page unavailable; no game screen is being observed."
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: android.net.http.SslError?
                ) {
                    handler?.cancel()
                    signal.text = SCREEN_NOT_DETECTED
                    gameStatus.text = "Secure connection could not be verified."
                }
            }
        }

        open.setOnClickListener {
            val url = address.text.toString().trim()
            if (!url.startsWith("https://", ignoreCase = true)) {
                Toast.makeText(this, "Enter an HTTPS game page.", Toast.LENGTH_LONG).show()
            } else {
                browser.loadUrl(url)
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 12)
            addView(TextView(this@MainActivity).apply {
                text = "Aviator Analyzer Pro"
                textSize = 20f
            })
            addView(signal)
            addView(gameStatus)
            addView(sampleStatus)
            addView(address)
            addView(open)
            addView(browser, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        setContentView(root)
    }

    private fun observeGame() {
        browser.evaluateJavascript(GAME_OBSERVATION_SCRIPT) { raw ->
            if (isFinishing || isDestroyed) return@evaluateJavascript
            try {
                val json = JSONObject(raw?.let { org.json.JSONTokener(it).nextValue().toString() } ?: "{}")
                val detected = json.optBoolean("detected")
                if (!detected) {
                    signal.text = SCREEN_NOT_DETECTED
                    gameStatus.text = "Waiting for a visible Aviator game and multiplier."
                    return@evaluateJavascript
                }

                val state = json.optString("state", "UNKNOWN")
                val multiplier = json.optDouble("multiplier", Double.NaN)
                    .takeIf { it.isFinite() && it >= 1.0 && it <= 100000.0 }
                val results = json.optJSONArray("results") ?: JSONArray()
                val newResults = (0 until results.length()).mapNotNull { index ->
                    results.optDouble(index).takeIf { it.isFinite() && it >= 1.0 && it <= 100000.0 }
                }
                val previousSampleSize = completedRounds.size
                appendVisibleResults(newResults)

                if (state == "CRASHED") {
                    val crashPoint = multiplier ?: previousMultiplier
                    if (completedRounds.size == previousSampleSize &&
                        crashPoint != null &&
                        crashPoint != lastRecordedCrash
                    ) {
                        completedRounds.add(crashPoint)
                        if (completedRounds.size > MAX_SAMPLE_SIZE) {
                            completedRounds.removeAt(0)
                        }
                        lastRecordedCrash = crashPoint
                    }
                } else if (state == "FLYING") {
                    lastRecordedCrash = null
                }

                previousMultiplier = multiplier ?: previousMultiplier
                gameStatus.text = buildString {
                    append("LIVE ANALYZING • ")
                    append(
                        when (state) {
                            "FLYING" -> "ROUND IN PROGRESS"
                            "CRASHED" -> "ROUND COMPLETE"
                            else -> "GAME DETECTED"
                        }
                    )
                    if (multiplier != null) append(" • ${format(multiplier)}x")
                }
                renderSignal(state)
                updateSampleStatus()
            } catch (_: Exception) {
                signal.text = SCREEN_NOT_DETECTED
                gameStatus.text = "Visible game data could not be read."
            }
        }
    }

    private fun appendVisibleResults(current: List<Double>) {
        if (current.isEmpty()) return
        val prior = completedRounds.toList()
        val appendOverlap = (minOf(prior.size, current.size) downTo 1)
            .firstOrNull { size -> prior.takeLast(size) == current.take(size) } ?: 0
        val prependOverlap = (minOf(prior.size, current.size) downTo 1)
            .firstOrNull { size -> current.takeLast(size) == prior.take(size) } ?: 0
        val additions = when {
            prior.isEmpty() -> current
            current.size >= prior.size && current.take(prior.size) == prior -> current.drop(prior.size)
            appendOverlap > 0 && appendOverlap >= prependOverlap -> current.drop(appendOverlap)
            prependOverlap > 0 -> current.take(current.size - prependOverlap).asReversed()
            else -> emptyList()
        }
        completedRounds.addAll(additions)
        if (completedRounds.size > MAX_SAMPLE_SIZE) {
            completedRounds.subList(0, completedRounds.size - MAX_SAMPLE_SIZE).clear()
        }
    }

    private fun renderSignal(state: String) {
        if (completedRounds.size < MINIMUM_SAMPLE) {
            signal.text = if (state == "FLYING") "LIVE ANALYZING" else "INSUFFICIENT DATA"
            return
        }

        val sample = completedRounds.takeLast(MINIMUM_SAMPLE)
        val highMultiplierRate = sample.count { it >= HIGH_MULTIPLIER } / sample.size.toDouble()
        signal.text = when {
            state == "CRASHED" -> "WAIT"
            highMultiplierRate <= LOW_HIGH_MULTIPLIER_RATE -> "LOW RISK ESTIMATE"
            highMultiplierRate >= HIGH_HIGH_MULTIPLIER_RATE -> "POSSIBLE HIGH MULTIPLIER"
            else -> "WAIT"
        }
    }

    private fun updateSampleStatus() {
        val sample = completedRounds.takeLast(MINIMUM_SAMPLE)
        sampleStatus.text = if (sample.size < MINIMUM_SAMPLE) {
            "Completed rounds: ${completedRounds.size}/$MINIMUM_SAMPLE"
        } else {
            val highCount = sample.count { it >= HIGH_MULTIPLIER }
            val percentage = (highCount * 100.0 / sample.size).toInt()
            "Recent sample: ≥2x in $highCount/${sample.size} ($percentage%) • historical, not predictive"
        }
    }

    private fun format(value: Double): String = String.format(Locale.US, "%.2f", value)

    override fun onDestroy() {
        handler.removeCallbacks(observer)
        if (::browser.isInitialized) {
            browser.stopLoading()
            browser.destroy()
        }
        super.onDestroy()
    }

    companion object {
        private const val SCREEN_NOT_DETECTED = "SCREEN NOT DETECTED"
        private const val OBSERVATION_INTERVAL_MS = 1000L
        private const val MINIMUM_SAMPLE = 20
        private const val MAX_SAMPLE_SIZE = 100
        private const val HIGH_MULTIPLIER = 2.0
        private const val LOW_HIGH_MULTIPLIER_RATE = 0.20
        private const val HIGH_HIGH_MULTIPLIER_RATE = 0.40

        private val GAME_OBSERVATION_SCRIPT = """
            (function() {
              const visible = el => {
                const r = el.getBoundingClientRect();
                const s = getComputedStyle(el);
                return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && s.display !== 'none';
              };
              const bodyText = document.body ? (document.body.innerText || '').slice(0, 12000) : '';
              const gameWords = /\b(aviator|crash game|cash out|place bet|bet amount|flight)\b/i;
              const multiplierPattern = /(\d{1,5}(?:[.,]\d{1,2})?)\s*[x×]/gi;
              const elements = document.body ? document.body.querySelectorAll('body *') : [];
              const exact = [];
              const lists = [];
              const gameStates = [];
              for (let i = 0; i < Math.min(elements.length, 7000); i++) {
                const el = elements[i];
                if (!visible(el)) continue;
                const text = (el.innerText || el.textContent || '').trim();
                if (!text || text.length > 2000) continue;
                const label = [
                  el.id || '',
                  typeof el.className === 'string' ? el.className : '',
                  el.getAttribute('aria-label') || '',
                  el.getAttribute('data-testid') || ''
                ].join(' ');
                const ancestry = [];
                let parent = el;
                for (let depth = 0; parent && depth < 4; depth++, parent = parent.parentElement) {
                  ancestry.push([
                    parent.id || '',
                    typeof parent.className === 'string' ? parent.className : '',
                    parent.getAttribute('aria-label') || '',
                    parent.getAttribute('data-testid') || ''
                  ].join(' '));
                }
                const context = (ancestry.join(' ') + ' ' + label).toLowerCase();
                const isHistory = /history|previous|recent|results|rounds|crash-list/.test(context);
                if (text.length <= 120 && !isHistory) gameStates.push(text);
                let match;
                const values = [];
                multiplierPattern.lastIndex = 0;
                while ((match = multiplierPattern.exec(text)) !== null && values.length < 100) {
                  const n = Number(match[1].replace(',', '.'));
                  if (Number.isFinite(n) && n >= 1 && n <= 100000) values.push(n);
                }
                if (!values.length) continue;
                const isLive = /current|multiplier|counter|odometer|live|flight/.test(context);
                if (values.length >= 2 && isHistory) {
                  lists.push({values: values, score: values.length});
                } else if (values.length === 1 && !isHistory) {
                  exact.push({value: values[0], score: isLive ? 2 : 1});
                }
              }
              exact.sort((a, b) => b.score - a.score);
              lists.sort((a, b) => b.score - a.score);
              const stateText = gameStates.join(' ');
              const crashed = /\b(crashed|round ended|round complete)\b/i.test(stateText);
              const flying = /\b(flying|in flight|cash out|cashout|plane flying)\b/i.test(stateText);
              const history = lists.length ? lists[0].values : [];
              const current = exact.length ? exact[0].value : null;
              const detected = gameWords.test(bodyText) && (current !== null || history.length > 0 || crashed || flying);
              return JSON.stringify({
                detected: detected,
                state: crashed ? 'CRASHED' : (flying && current !== null ? 'FLYING' : 'UNKNOWN'),
                multiplier: current,
                results: history
              });
            })();
        """.trimIndent()
    }
}
