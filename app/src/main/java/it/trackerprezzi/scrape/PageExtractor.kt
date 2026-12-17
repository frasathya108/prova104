package it.trackerprezzi.scrape

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Apre una pagina in una WebView invisibile e ne legge il prezzo con extract.js.
 * Usa un vero motore Chrome, quindi funziona anche con i siti che caricano il prezzo via JavaScript,
 * e condivide i cookie con il browser dell'app (es. consenso cookie o verifica Amazon gia' fatti).
 */
class PageExtractor(private val context: Context) {

    suspend fun extract(url: String, selector: String?, timeoutMs: Long = 30_000): ExtractResult? =
        withContext(Dispatchers.Main) {
            val webView = createWebView()
            try {
                withTimeoutOrNull(timeoutMs) { load(webView, url, selector) }
            } finally {
                webView.stopLoading()
                webView.webViewClient = WebViewClient()
                webView.destroy()
            }
        }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView = WebView(context.applicationContext).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.loadsImagesAutomatically = false
        settings.blockNetworkImage = true
        settings.mediaPlaybackRequiresUserGesture = true
        // dimensioni da telefono, cosi' la pagina ha un layout e l'euristica puo' misurare gli elementi
        measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2200, View.MeasureSpec.EXACTLY),
        )
        layout(0, 0, 1080, 2200)
    }

    private suspend fun load(webView: WebView, url: String, selector: String?): ExtractResult? =
        suspendCancellableCoroutine { cont ->
            val handler = Handler(Looper.getMainLooper())
            // tentativi dopo il caricamento: alcuni siti scrivono il prezzo qualche secondo dopo
            val delays = longArrayOf(1_500, 3_500, 6_500, 10_000, 15_000)
            var started = false
            var best: ExtractResult? = null

            fun finish(r: ExtractResult?) {
                handler.removeCallbacksAndMessages(null)
                if (cont.isActive) cont.resume(r)
            }

            fun attempt(i: Int) {
                if (!cont.isActive) return
                webView.evaluateJavascript(Scripts.extract(context, selector)) { raw ->
                    val r = ExtractResult.fromJsResult(raw)
                    if (r != null) {
                        if (r.price != null) {
                            finish(r)
                            return@evaluateJavascript
                        }
                        val prev = best
                        if (prev == null || (prev.title.isBlank() && r.title.isNotBlank()) || r.available == false) best = r
                    }
                    if (i + 1 < delays.size) handler.postDelayed({ attempt(i + 1) }, delays[i + 1] - delays[i])
                    else finish(best)
                }
            }

            fun startAttempts() {
                if (started) return
                started = true
                handler.postDelayed({ attempt(0) }, delays[0])
            }

            webView.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val scheme = request.url.scheme
                    return scheme != "http" && scheme != "https"
                }

                override fun onPageFinished(view: WebView, finishedUrl: String) {
                    startAttempts()
                }
            }
            // se la pagina non finisce mai di caricare (pubblicita', tracker...) si prova comunque
            handler.postDelayed({ startAttempts() }, 9_000)
            cont.invokeOnCancellation { handler.removeCallbacksAndMessages(null) }
            webView.loadUrl(url)
        }
}
