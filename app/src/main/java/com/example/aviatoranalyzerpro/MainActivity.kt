package com.example.aviatoranalyzerpro

import android.app.Activity
import android.os.Bundle
import android.webkit.*
import android.widget.*
import android.view.ViewGroup
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var address: EditText
    private lateinit var status: TextView
    private lateinit var report: TextView
    private lateinit var browser: WebView
    private val resourceUrls = linkedSetOf<String>()
    private val details = linkedMapOf<String, String>()
    private var scanCount = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 12, 12, 12)
        }
        val heading = TextView(this).apply {
            text = "Aviator Analyzer Pro  •  v0.2"
            textSize = 20f
        }
        address = EditText(this).apply {
            hint = "যেকোনো HTTPS ওয়েবসাইটের লিংক দিন"
            setSingleLine(true)
            textSize = 14f
        }
        val open = Button(this).apply { text = "ওয়েবসাইট খুলুন ও অটো স্ক্যান" }
        status = TextView(this).apply { text = "অপেক্ষমাণ — HTTPS ওয়েবসাইট খুলুন"; textSize = 13f }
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
                    val u = request?.url ?: return true
                    if (u.scheme != "https") {
                        status.text = "নিরাপত্তার জন্য শুধু HTTPS লিংক অনুমোদিত"
                        return true
                    }
                    return false
                }
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    resourceUrls.clear(); details.clear(); scanCount = 0
                    status.text = "পেজ লোড হচ্ছে — স্বয়ংক্রিয় স্ক্যান প্রস্তুত"
                }
                override fun onPageFinished(view: WebView?, url: String?) {
                    status.text = "পেজ লোড হয়েছে — Resource স্ক্যান চলছে"
                    startAutoScan()
                }
                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true) status.text = "পেজ লোড হয়নি: ${error?.description}"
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
        root.addView(address)
        root.addView(open)
        root.addView(status)
        root.addView(reportScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(browser, LinearLayout.LayoutParams(-1, 0, 2f))
        setContentView(root)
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
            window.__aaProObserver = new PerformanceObserver(collect);
            window.__aaProObserver.observe({entryTypes:['resource']});
            return "observer-started";
          })();
        """.trimIndent()
        browser.evaluateJavascript(js) {
            // Periodically collect the public Resource Timing entries while this page remains open.
            browser.postDelayed(object : Runnable {
                override fun run() {
                    if (isFinishing || isDestroyed) return
                    browser.evaluateJavascript(
                        "(function(){try{return JSON.stringify(Object.values(window.__aaProSeen||{}).slice(0,300));}catch(e){return '[]';}})();"
                    ) { value -> consumeResults(value) }
                    browser.postDelayed(this, 4000)
                }
            }, 1500)
        }
    }

    private fun consumeResults(raw: String?) {
        try {
            val decoded = if (raw.isNullOrBlank() || raw == "null") "[]" else org.json.JSONTokener(raw).nextValue().toString()
            val arr = JSONArray(decoded)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                if (url.startsWith("https://")) {
                    resourceUrls.add(url)
                    details[url] = "${o.optString("type")} • ${o.optLong("size")} bytes"
                }
            }
            scanCount++
            renderReport()
        } catch (_: Exception) {
            status.text = "Resource তালিকা পড়া যায়নি; কিছু সাইট সীমাবদ্ধ করতে পারে"
        }
    }

    private fun renderReport() {
        val scripts = resourceUrls.count { it.contains(".js", true) }
        val jsons = resourceUrls.count { it.contains(".json", true) }
        val apiLike = resourceUrls.count { it.contains("/api/", true) || details[it]?.contains("fetch") == true || details[it]?.contains("xmlhttprequest") == true }
        val sb = StringBuilder()
        sb.append("স্বয়ংক্রিয় Resource রিপোর্ট\n")
        sb.append("স্ক্যান আপডেট: $scanCount\n")
        sb.append("মোট শনাক্ত URL: ${resourceUrls.size}\n")
        sb.append("JS-ধরনের URL: $scripts\nJSON-ধরনের URL: $jsons\nAPI-ধরনের URL: $apiLike\n\n")
        sb.append("Resource তালিকা (সর্বোচ্চ 100টি):\n")
        resourceUrls.take(100).forEachIndexed { index, url ->
            sb.append("${index + 1}. ${details[url] ?: "resource"}\n$url\n\n")
        }
        sb.append("বিশ্লেষণের সীমা:\n")
        sb.append("• এটি Resource URL ও Resource Timing metadata দেখে; সব ফাইলের source code ডাউনলোড/পড়া হয় না।\n")
        sb.append("• Cross-origin, encrypted, authenticated বা server-side code দেখা নাও যেতে পারে।\n")
        sb.append("• URL-এ API শব্দ থাকা মানেই গেমের ফলাফল বা ফিক্সড Crash Point প্রকাশ পেয়েছে—এমন নয়।\n")
        sb.append("• এই সংস্করণ ভবিষ্যৎ Crash Point অনুমান বা betting signal দেয় না।\n")
        report.text = sb.toString()
        status.text = "অটো স্ক্যান সক্রিয় • ${resourceUrls.size}টি Resource URL শনাক্ত"
    }

    override fun onDestroy() {
        if (::browser.isInitialized) {
            browser.stopLoading()
            browser.destroy()
        }
        super.onDestroy()
    }
}
