package it.trackerprezzi

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import it.trackerprezzi.notify.Notifier
import it.trackerprezzi.scrape.UrlUtils
import it.trackerprezzi.ui.AppNav
import it.trackerprezzi.ui.theme.TrackerTheme

class MainActivity : ComponentActivity() {
    /** Link arrivato da "Condividi" in un'altra app. */
    private val sharedUrl = mutableStateOf<String?>(null)
    /** Prodotto da aprire dopo il tocco su una notifica. */
    private val openProduct = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            TrackerTheme {
                AppNav(sharedUrl = sharedUrl, openProduct = openProduct)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            UrlUtils.findUrl(text)?.let { sharedUrl.value = it }
        }
        val id = intent.getLongExtra(Notifier.EXTRA_PRODUCT_ID, -1L)
        if (id > 0) openProduct.value = id
    }
}
