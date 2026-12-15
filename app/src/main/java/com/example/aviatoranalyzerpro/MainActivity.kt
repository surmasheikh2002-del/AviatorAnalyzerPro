package com.example.aviatoranalyzerpro

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.*
import android.widget.*
import org.json.JSONArray
import kotlin.math.max

class MainActivity : Activity() {
    private lateinit var address: EditText
    private lateinit var monitorStatus: TextView
    private lateinit var signal: TextView
    private lateinit var report: TextView
    private lateinit var browser: WebView
    private val resourceUrls = linkedSetOf<String>()
    private val details = linkedMapOf<String, String>()
    private val rounds = mutableListOf<Double>()
    private var lastSnapshot = emptyList<Double>()
    private var scanCount = 0
    private var pageLoaded = false
    private var storageWarning = false
    private val handler = Handler(Looper.getMainLooper())

    private val monitor = object : Runnable {
        override fun run() {
            if (!pageLoaded || isFinishing || isDestroyed) return
            collectVisibleResults()
            scanResources()
            handler.postDelayed(this, MONITOR_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadSavedData()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 12)
        }
        val heading = TextView(this).apply {
            text = "Aviator Analyzer Pro  •  v0.3"
            textSize = 20f
        }
        signal = TextView(this).apply {
            textSize = 22f
            setPadding(10, 8, 10, 8)
            text = "INSUFFICIENT DATA"
        }
        monitorStatus = TextView(this).apply {
            text = if (storageWarning) {
                "Local history could not be loaded • DATA UNAVAILABLE until new results are recorded"
            } else {
                "DATA UNAVAILABLE • Open an authorized HTTPS game page"
            }
            textSize = 13f
        }
        address = EditText(this).apply {
            hint = "যেকোনো HTTPS ওয়েবসাইটের লিংক দিন"
            setSingleLine(true)
            textSize = 14f
        }
        val open = Button(this).apply { text = "ওয়েবসাইট খুলুন ও অটো স্ক্যান" }
        report = TextView(this).apply {
            text = "স্ক্যান রিপোর্ট এখানে দেখা যাবে।\nশুধু প্রকাশ্য ব্রাউজার Resource পরীক্ষা করা হবে।"
            textSize = 13f
        }
        val reportScroll = ScrollView(this).apply { addView(report) }
        browser = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val url = request?.url ?: return true
                    if (url.scheme != "https") {
                        monitorStatus.text = "শুধু HTTPS লিংক অনুমোদিত • DATA UNAVAILABLE"
                        return true
                    }
                    return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    pageLoaded = false
                    handler.removeCallbacks(monitor)
                    resourceUrls.clear()
                    details.clear()
                    scanCount = 0
                    monitorStatus.text = "পেজ লোড হচ্ছে • DATA UNAVAILABLE"
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    pageLoaded = true
                    monitorStatus.text = "LIVE MONITORING • Visible page data is being checked"
                    startAutoScan()
                    handler.removeCallbacks(monitor)
                    handler.post(monitor)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        pageLoaded = false
                        handler.removeCallbacks(monitor)
                        monitorStatus.text = "পেজ লোড হয়নি • DATA UNAVAILABLE: ${error?.description ?: "network error"}"
                    }
                }

                override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: android.net.http.SslError?) {
                    handler?.cancel()
                    monitorStatus.text = "নিরাপদ সংযোগ যাচাই ব্যর্থ • DATA UNAVAILABLE"
                }
            }
            webChromeClient = WebChromeClient()
        }

        open.setOnClickListener {
            val raw = address.text.toString().trim()
            if (!raw.startsWith("https://", true)) {
                Toast.makeText(this, "https:// দিয়ে শুরু হওয়া লিংক দিন", Toast.LENGTH_LONG).show()
            } else {
                browser.loadUrl(raw)
            }
        }

        root.addView(heading)
        root.addView(signal)
        root.addView(monitorStatus)
        root.addView(address)
        root.addView(open)
        root.addView(reportScroll, LinearLayout.LayoutParams(-1, 0, 1.2f))
        root.addView(browser, LinearLayout.LayoutParams(-1, 0, 2f))
        setContentView(root)
        renderAnalysis()
    }

    private fun startAutoScan() {
        val js = """
          (function(){
            if (window.__aaProObserver) return "observer-already-running";
            window.__aaProSeen = window.__aaProSeen || {};
            function collect(){
              try {
                const es = performance.getEntriesByType('resource') || [];
                for (const e of es) {
                  const u = e.name || '';
                  if (!/^https:\/\//i.test(u)) continue;
                  const typ = (e.initiatorType || 'unknown').toLowerCase();
                  const relevant = /\.js([?#]|$)|\.json([?#]|$)|script|fetch|xmlhttprequest|websocket/i.test(u + ' ' + typ);
                  if (relevant) window.__aaProSeen[u] = {url:u, type:typ, size:e.transferSize || 0};
                }
              } catch(e) {}
            }
            collect();
            try {
              window.__aaProObserver = new PerformanceObserver(collect);
              window.__aaProObserver.observe({entryTypes:['resource']});
            } catch(e) {}
            return "observer-started";
          })();
        """.trimIndent()
        browser.evaluateJavascript(js, null)
    }

    private fun collectVisibleResults() {
        val js = """
          (function(){
            try {
              const multiplier = /(\d{1,5}(?:[.,]\d{1,2})?)\s*[x×]/gi;
              const keywords = /\b(history|previous|past rounds?|recent rounds?|results?)\b/i;
              const nodes = document.body ? document.body.querySelectorAll('body *') : [];
              const candidates = [];
              const limit = Math.min(nodes.length, 5000);
              for (let i = 0; i < limit; i++) {
                const el = nodes[i];
                if (!el.getClientRects().length) continue;
                const text = (el.innerText || '').trim();
                if (!text || text.length > 2500) continue;
                const values = [];
                let match;
                multiplier.lastIndex = 0;
                while ((match = multiplier.exec(text)) !== null && values.length < 200) {
                  const n = Number(match[1].replace(',', '.'));
                  if (Number.isFinite(n) && n >= 1 && n <= 100000) values.push(n);
                }
                if (values.length >= 3 || (values.length >= 1 && keywords.test(text))) {
                  candidates.push({values:values, textLength:text.length, keyword:keywords.test(text)});
                }
              }
              candidates.sort((a,b) =>
                (Number(b.keyword) - Number(a.keyword)) ||
                (b.values.length - a.values.length) ||
                (a.textLength - b.textLength)
              );
              return JSON.stringify(candidates.length ? candidates[0].values : []);
            } catch(e) { return '[]'; }
          })();
        """.trimIndent()
        browser.evaluateJavascript(js) { value ->
            try {
                val decoded = if (value.isNullOrBlank() || value == "null") "[]" else
                    org.json.JSONTokener(value).nextValue().toString()
                val array = JSONArray(decoded)
                val visible = (0 until array.length()).mapNotNull { index ->
                    array.optDouble(index).takeIf { it.isFinite() && it >= 1.0 && it <= 100000.0 }
                }
                if (visible.isNotEmpty()) {
                    val added = appendNewResults(visible)
                    monitorStatus.text = if (added > 0) {
                        "LIVE MONITORING • $added completed result(s) recorded • refresh ${MONITOR_INTERVAL_MS / 1000}s"
                    } else {
                        "LIVE MONITORING • Visible results detected • refresh ${MONITOR_INTERVAL_MS / 1000}s"
                    }
                } else {
                    monitorStatus.text =
                        "DATA UNAVAILABLE • No accessible visible results list detected • refresh ${MONITOR_INTERVAL_MS / 1000}s"
                }
                renderAnalysis()
            } catch (_: Exception) {
                monitorStatus.text = "DATA UNAVAILABLE • Visible result data could not be read"
            }
        }
    }

    private fun appendNewResults(current: List<Double>): Int {
        if (current == lastSnapshot) return 0
        if (lastSnapshot.isEmpty()) {
            lastSnapshot = current
            rounds.addAll(current)
            trimAndSave()
            return current.size
        }

        val appendOverlap = overlap(lastSnapshot, current)
        val prependOverlap = overlap(current, lastSnapshot)
        val added = when {
            current.size >= lastSnapshot.size && current.take(lastSnapshot.size) == lastSnapshot ->
                current.drop(lastSnapshot.size)
            appendOverlap > 0 && appendOverlap >= prependOverlap -> current.drop(appendOverlap)
            prependOverlap > 0 -> current.take(current.size - prependOverlap).asReversed()
            else -> emptyList()
        }
        lastSnapshot = current
        if (added.isNotEmpty()) {
            rounds.addAll(added)
            trimAndSave()
        } else {
            saveSnapshot()
        }
        return added.size
    }

    private fun overlap(old: List<Double>, new: List<Double>): Int {
        for (size in minOf(old.size, new.size) downTo 1) {
            if (old.takeLast(size) == new.take(size)) return size
        }
        return 0
    }

    private fun scanResources() {
        browser.evaluateJavascript(
            "(function(){try{return JSON.stringify(Object.values(window.__aaProSeen||{}).slice(0,300));}catch(e){return '[]';}})();"
        ) { value ->
            try {
                val decoded = if (value.isNullOrBlank() || value == "null") "[]" else
                    org.json.JSONTokener(value).nextValue().toString()
                val array = JSONArray(decoded)
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val url = item.optString("url")
                    if (url.startsWith("https://")) {
                        resourceUrls.add(url)
                        details[url] = "${item.optString("type")} • ${item.optLong("size")} bytes"
                    }
                }
                scanCount++
                renderAnalysis()
            } catch (_: Exception) {
                monitorStatus.text = "Resource তালিকা পড়া যায়নি; কিছু সাইট সীমাবদ্ধ করতে পারে"
            }
        }
    }

    private fun renderAnalysis() {
        val latest = rounds.takeLast(10)
        val signalLabel = when {
            rounds.size < 10 -> "INSUFFICIENT DATA"
            latest.count { it < HIGH_MULTIPLIER } >= 8 && rounds.size >= 20 -> "LOW RISK OBSERVATION"
            latest.count { it >= HIGH_MULTIPLIER } >= 5 -> "HIGH RISK"
            rounds.takeLast(5).count { it >= HIGH_MULTIPLIER } >= 3 -> "WAIT"
            else -> "OBSERVE"
        }
        signal.text =
            "$signalLabel\nSample: ${rounds.size} • Analysis confidence: ${minOf(rounds.size, 100)}% (sample adequacy only)"

        val text = StringBuilder()
        text.append("Statistical signal (descriptive only)\n")
        text.append("Signal updates when a new completed result is detected.\n")
        text.append("Displayed analysis confidence reflects sample adequacy only, not prediction confidence. Prior rounds do not predict the next round.\n\n")
        text.append("Historical analysis\n")
        for (window in ANALYSIS_WINDOWS) {
            val values = rounds.takeLast(window)
            if (values.isEmpty()) {
                text.append("${window} rounds: no recorded results\n")
                continue
            }
            val low = values.count { it < HIGH_MULTIPLIER }
            val high = values.size - low
            val midpoint = values.size / 2
            val firstAverage = values.take(midpoint).averageOrNull()
            val recentAverage = values.drop(midpoint).averageOrNull()
            val trend = if (firstAverage == null || recentAverage == null) "not enough data" else when {
                recentAverage > firstAverage * 1.05 -> "higher observed average"
                recentAverage < firstAverage * 0.95 -> "lower observed average"
                else -> "similar observed average"
            }
            text.append(
                "${window} rounds (n=${values.size}): mean ${format(values.average())}x, " +
                    "low <2x $low (${percent(low, values.size)}%), high ≥2x $high (${percent(high, values.size)}%)\n"
            )
            text.append(
                "  Current streak: ${currentStreak(values)} • Longest low/high streak: " +
                    "${longestStreak(values, true)}/${longestStreak(values, false)} • Trend: $trend\n"
            )
        }
        text.append("\nData collection limits\n")
        text.append("Only visible rendered page text is examined; no hidden API, authenticated payload, or protected data is accessed.\n")
        text.append("If results are drawn in a canvas, hidden, or blocked by the site, they cannot be collected. No missing result is inferred.\n")
        text.append("Streaks and trends follow the visible list order, which may not be chronological. Signals describe past samples only; they are not betting recommendations or guaranteed predictions.\n\n")
        text.append("Automatic Resource report\n")
        text.append("Scan updates: $scanCount • URLs: ${resourceUrls.size}\n")
        text.append(
            "JS-like: ${resourceUrls.count { it.contains(".js", true) }} • " +
                "JSON-like: ${resourceUrls.count { it.contains(".json", true) }} • " +
                "API-like: ${resourceUrls.count { it.contains("/api/", true) || details[it]?.contains("fetch") == true || details[it]?.contains("xmlhttprequest") == true }}\n\n"
        )
        resourceUrls.take(100).forEachIndexed { index, url ->
            text.append("${index + 1}. ${details[url] ?: "resource"}\n$url\n\n")
        }
        report.text = text.toString()
    }

    private fun currentStreak(values: List<Double>): String {
        if (values.isEmpty()) return "none"
        val isLow = values.last() < HIGH_MULTIPLIER
        var count = 0
        for (value in values.asReversed()) {
            if ((value < HIGH_MULTIPLIER) == isLow) count++ else break
        }
        return "${if (isLow) "low" else "high"} × $count"
    }

    private fun longestStreak(values: List<Double>, low: Boolean): Int {
        var longest = 0
        var current = 0
        values.forEach { value ->
            if ((value < HIGH_MULTIPLIER) == low) {
                current++
                longest = max(longest, current)
            } else {
                current = 0
            }
        }
        return longest
    }

    private fun trimAndSave() {
        if (rounds.size > MAX_STORED_ROUNDS) {
            rounds.subList(0, rounds.size - MAX_STORED_ROUNDS).clear()
        }
        val preferences = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
        val values = JSONArray()
        rounds.forEach(values::put)
        preferences.edit().putString(KEY_ROUNDS, values.toString()).apply()
        saveSnapshot()
    }

    private fun saveSnapshot() {
        val values = JSONArray()
        lastSnapshot.forEach(values::put)
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
            .putString(KEY_SNAPSHOT, values.toString())
            .apply()
    }

    private fun loadSavedData() {
        val preferences = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
        try {
            val values = JSONArray(preferences.getString(KEY_ROUNDS, "[]"))
            for (i in 0 until values.length()) {
                val value = values.optDouble(i)
                if (value.isFinite() && value >= 1.0 && value <= 100000.0) rounds.add(value)
            }
            val snapshot = JSONArray(preferences.getString(KEY_SNAPSHOT, "[]"))
            lastSnapshot = (0 until snapshot.length()).mapNotNull { index ->
                snapshot.optDouble(index).takeIf { it.isFinite() && it >= 1.0 && it <= 100000.0 }
            }
        } catch (_: Exception) {
            rounds.clear()
            lastSnapshot = emptyList()
            storageWarning = true
        }
    }

    private fun percent(part: Int, total: Int): Int = if (total == 0) 0 else (part * 100.0 / total).toInt()

    private fun format(value: Double): String = String.format(java.util.Locale.US, "%.2f", value)

    private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()

    override fun onDestroy() {
        handler.removeCallbacks(monitor)
        if (::browser.isInitialized) {
            browser.stopLoading()
            browser.destroy()
        }
        super.onDestroy()
    }

    companion object {
        private const val PREFERENCES = "aviator_history"
        private const val KEY_ROUNDS = "rounds"
        private const val KEY_SNAPSHOT = "last_visible_snapshot"
        private const val MAX_STORED_ROUNDS = 10000
        private const val MONITOR_INTERVAL_MS = 4000L
        private const val HIGH_MULTIPLIER = 2.0
        private val ANALYSIS_WINDOWS = listOf(10, 20, 50, 100)
    }
}
