package it.trackerprezzi.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import it.trackerprezzi.Format
import it.trackerprezzi.data.Product
import it.trackerprezzi.scrape.ExtractResult
import it.trackerprezzi.scrape.Scripts
import it.trackerprezzi.scrape.UrlUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Riceve dalla pagina l'elemento toccato in modalita' "tocca il prezzo". */
private class PickerBridge(private val onPick: (String, String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onPicked(selector: String, text: String) {
        main.post { onPick(selector, text) }
    }
}

private data class TrackRequest(val result: ExtractResult?, val selector: String?, val pickedText: String?)

private suspend fun WebView.extractNow(context: Context, selector: String?): ExtractResult? =
    suspendCancellableCoroutine { cont ->
        evaluateJavascript(Scripts.extract(context, selector)) { raw ->
            if (cont.isActive) cont.resume(ExtractResult.fromJsResult(raw))
        }
    }

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    vm: TrackerViewModel,
    startUrl: String?,
    onBack: () -> Unit,
    onOpenProduct: (Long) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val snackbar = remember { SnackbarHostState() }

    var address by remember { mutableStateOf(startUrl ?: "") }
    var addressFocused by remember { mutableStateOf(false) }
    var currentUrl by remember { mutableStateOf(startUrl ?: "") }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var extracting by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf<TrackRequest?>(null) }
    var tracked by remember { mutableStateOf<Product?>(null) }
    var picked by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pageLoads by remember { mutableIntStateOf(0) }

    val bridge = remember { PickerBridge { selector, text -> picked = selector to text } }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            addJavascriptInterface(bridge, "AndroidPicker")
        }
    }

    fun syncNav(view: WebView) {
        canGoBack = view.canGoBack()
        canGoForward = view.canGoForward()
    }

    fun loadInput(input: String) {
        val url = UrlUtils.toLoadableUrl(input) ?: return
        focus.clearFocus()
        webView.loadUrl(url)
    }

    fun stopPicker() {
        picking = false
        webView.evaluateJavascript(Scripts.STOP_PICKER, null)
    }

    fun startPicker() {
        request = null
        picking = true
        webView.evaluateJavascript(Scripts.picker(context), null)
    }

    fun runExtract(selector: String?, pickedText: String? = null) {
        extracting = true
        webView.evaluateJavascript(Scripts.extract(context, selector)) { raw ->
            extracting = false
            request = TrackRequest(ExtractResult.fromJsResult(raw), selector, pickedText)
        }
    }

    DisposableEffect(webView) {
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                val uri = req.url
                return when (uri.scheme) {
                    "http", "https" -> false
                    "intent" -> {
                        // es. Amazon prova ad aprire la sua app: si usa il link web di riserva, se c'e'
                        val fallback = runCatching {
                            Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url")
                        }.getOrNull()
                        if (fallback != null) view.loadUrl(fallback)
                        true
                    }
                    else -> true
                }
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                currentUrl = url
                if (!addressFocused) address = url
                picking = false
            }

            override fun onPageFinished(view: WebView, url: String) {
                currentUrl = url
                if (!addressFocused) address = url
                syncNav(view)
                pageLoads++
                // salva subito i cookie (consenso, verifiche anti-bot superate): li usano anche i controlli in background
                CookieManager.getInstance().flush()
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                // anche per i siti che cambiano pagina senza ricaricare (Amazon, Subito)
                currentUrl = url
                if (!addressFocused) address = url
                syncNav(view)
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress = newProgress
            }
        }
        if (webView.url == null) {
            val first = startUrl?.let { UrlUtils.toLoadableUrl(it) }
            if (first != null) webView.loadUrl(first)
        }
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> webView.onPause()
                Lifecycle.Event.ON_RESUME -> webView.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // il link aperto e' gia' tra i prodotti seguiti?
    LaunchedEffect(currentUrl) {
        tracked = vm.findTracked(currentUrl)
    }

    // se la pagina aperta e' di un prodotto gia' seguito, ne aggiorna il prezzo gratis
    LaunchedEffect(pageLoads, tracked?.id) {
        val t = tracked ?: return@LaunchedEffect
        if (pageLoads == 0) return@LaunchedEffect
        delay(2_500)
        val r = webView.extractNow(context, t.selector) ?: return@LaunchedEffect
        if (r.price != null && UrlUtils.normalize(r.url) == t.url) {
            vm.updateFromPage(t.id, r)
            tracked = vm.findTracked(t.url)
        }
    }

    // l'utente ha toccato un elemento in modalita' "tocca il prezzo"
    LaunchedEffect(picked) {
        val (selector, text) = picked ?: return@LaunchedEffect
        picked = null
        stopPicker()
        runExtract(selector, text)
    }

    BackHandler(enabled = picking || canGoBack) {
        if (picking) stopPicker() else webView.goBack()
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.Default.Close, contentDescription = "Chiudi") }
                    },
                    title = {
                        TextField(
                            value = address,
                            onValueChange = { address = it },
                            singleLine = true,
                            placeholder = { Text("Cerca o scrivi un link") },
                            textStyle = MaterialTheme.typography.bodyMedium,
                            shape = RoundedCornerShape(24.dp),
                            colors = TextFieldDefaults.colors(
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { loadInput(address) }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 4.dp)
                                .onFocusChanged { addressFocused = it.isFocused },
                        )
                    },
                    actions = {
                        IconButton(onClick = { webView.reload() }) { Icon(Icons.Default.Refresh, contentDescription = "Ricarica") }
                    },
                )
                if (progress in 1..99) {
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        bottomBar = {
            BottomAppBar {
                IconButton(onClick = { webView.goBack() }, enabled = canGoBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                }
                IconButton(onClick = { webView.goForward() }, enabled = canGoForward) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Avanti")
                }
                Spacer(Modifier.weight(1f))
                val existing = tracked
                when {
                    picking -> OutlinedButton(onClick = { stopPicker() }) { Text("Annulla") }
                    existing != null -> FilledTonalButton(onClick = { onOpenProduct(existing.id) }) {
                        Text("Già seguito · ${Format.price(existing.currentPrice, existing.currency)}")
                    }
                    else -> Button(
                        onClick = { runExtract(null) },
                        enabled = !extracting && currentUrl.startsWith("http"),
                    ) {
                        if (extracting) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("Segui prezzo")
                    }
                }
                Spacer(Modifier.width(8.dp))
            }
        },
    ) { pad ->
        Box(
            Modifier
                .padding(pad)
                .fillMaxSize()
        ) {
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
            if (picking) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(12.dp),
                ) {
                    Text(
                        "👆 Tocca il prezzo sulla pagina",
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }

    request?.let { req ->
        TrackDialog(
            req = req,
            onDismiss = { request = null },
            onPick = { startPicker() },
            onConfirm = { title, target ->
                val result = req.result ?: return@TrackDialog
                request = null
                scope.launch {
                    val id = vm.track(result, title, req.selector, target)
                    tracked = vm.findTracked(currentUrl)
                    val answer = snackbar.showSnackbar(
                        message = "Aggiunto ai prodotti seguiti",
                        actionLabel = "Apri",
                        duration = SnackbarDuration.Short,
                    )
                    if (answer == SnackbarResult.ActionPerformed) onOpenProduct(id)
                }
            },
        )
    }
}

@Composable
private fun TrackDialog(
    req: TrackRequest,
    onDismiss: () -> Unit,
    onPick: () -> Unit,
    onConfirm: (title: String, target: Double?) -> Unit,
) {
    val r = req.result
    val price = r?.price
    var title by remember(req) { mutableStateOf(r?.title.orEmpty()) }
    var target by remember(req) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (price != null) "Seguire questo prodotto?" else "Prezzo non trovato") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (r?.blocked == true) {
                    Text(
                        "Il sito sta chiedendo una verifica (captcha). Completala sulla pagina e riprova.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (r != null && price != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProductImage(r.image, Modifier.size(64.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                Format.price(price, r.currency.ifBlank { "EUR" }),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                sourceLabel(r.source, req.selector != null),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (r.source == "heuristic") MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (r.available == false) {
                                Text("Al momento non disponibile", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Nome") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it },
                        label = { Text("Avvisami sotto i… (facoltativo)") },
                        suffix = { Text(Format.currencySymbol(r.currency)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = onPick) { Text("Il prezzo è sbagliato? Toccalo sulla pagina") }
                } else {
                    Text(
                        if (req.selector != null)
                            "Nell'elemento che hai toccato (\"${req.pickedText.orEmpty()}\") non c'è un prezzo. Riprova toccando proprio la cifra."
                        else
                            "Su questa pagina non ho riconosciuto un prezzo. Se è la pagina di un prodotto, tocca tu il prezzo e lo seguo da lì.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            if (price != null) {
                Button(onClick = { onConfirm(title, Format.parseUserPrice(target)) }) { Text("Segui") }
            } else {
                Button(onClick = onPick) { Text("Tocca il prezzo") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}
