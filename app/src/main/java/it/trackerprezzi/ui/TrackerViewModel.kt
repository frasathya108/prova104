package it.trackerprezzi.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import it.trackerprezzi.Format
import it.trackerprezzi.TrackerApp
import it.trackerprezzi.data.NotifyMode
import it.trackerprezzi.data.PricePoint
import it.trackerprezzi.data.Product
import it.trackerprezzi.scrape.ExtractResult
import it.trackerprezzi.scrape.PageExtractor
import it.trackerprezzi.work.PriceCheckWorker
import it.trackerprezzi.work.Scheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RefreshState(val running: Boolean = false, val done: Int = 0, val total: Int = 0)

class TrackerViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TrackerApp
    private val repo = app.repository
    val settings = app.settings

    val products: StateFlow<List<Product>> =
        repo.products.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val refresh: StateFlow<RefreshState> =
        WorkManager.getInstance(application)
            .getWorkInfosForUniqueWorkFlow(Scheduler.MANUAL)
            .map { infos ->
                val active = infos.firstOrNull { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
                if (active == null) RefreshState()
                else RefreshState(
                    running = true,
                    done = active.progress.getInt(PriceCheckWorker.KEY_DONE, 0),
                    total = active.progress.getInt(PriceCheckWorker.KEY_TOTAL, 0),
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RefreshState())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    /** Id del prodotto che si sta controllando a mano, per mostrare la rotellina. */
    var checkingId by mutableStateOf<Long?>(null)
        private set

    fun product(id: Long): Flow<Product?> = repo.product(id)
    fun points(id: Long): Flow<List<PricePoint>> = repo.points(id)

    fun refreshAll() = Scheduler.checkAllNow(app)

    fun checkOne(id: Long) {
        if (checkingId != null) return
        viewModelScope.launch {
            checkingId = id
            try {
                val p = repo.get(id) ?: return@launch
                val result = PageExtractor(app).extract(p.url, p.selector)
                repo.applyCheck(id, result)
                val updated = repo.get(id)
                val msg = when {
                    result?.price == null -> updated?.lastError ?: "Prezzo non trovato"
                    p.currentPrice == null || updated?.currentPrice == p.currentPrice -> "Prezzo invariato: ${Format.price(updated?.currentPrice, p.currency)}"
                    else -> "Prezzo aggiornato: ${Format.price(p.currentPrice, p.currency)} → ${Format.price(updated?.currentPrice, p.currency)}"
                }
                _messages.emit(msg)
            } finally {
                checkingId = null
            }
        }
    }

    suspend fun findTracked(url: String): Product? = if (url.startsWith("http")) repo.findByUrl(url) else null

    suspend fun track(result: ExtractResult, title: String, selector: String?, target: Double?): Long =
        repo.add(result, title, selector, target)

    /** Prezzo letto dalla pagina che l'utente sta guardando nel browser dell'app. */
    suspend fun updateFromPage(id: Long, result: ExtractResult) {
        repo.applyCheck(id, result)
    }

    fun setTarget(id: Long, target: Double?) = viewModelScope.launch { repo.setTarget(id, target) }
    fun setNotify(id: Long, enabled: Boolean) = viewModelScope.launch { repo.setNotify(id, enabled) }
    fun clearSelector(id: Long) = viewModelScope.launch { repo.setSelector(id, null) }
    fun rename(id: Long, title: String) = viewModelScope.launch { repo.rename(id, title) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }

    fun setInterval(hours: Int) {
        settings.intervalHours = hours
        Scheduler.schedule(app, hours, replace = true)
    }

    fun setNotifyMode(mode: NotifyMode) { settings.notifyMode = mode }
    fun setNotifyRestock(enabled: Boolean) { settings.notifyRestock = enabled }
}
