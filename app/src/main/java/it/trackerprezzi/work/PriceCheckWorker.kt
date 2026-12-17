package it.trackerprezzi.work

import android.content.Context
import android.os.SystemClock
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import it.trackerprezzi.app
import it.trackerprezzi.notify.Notifier
import it.trackerprezzi.scrape.ExtractResult
import it.trackerprezzi.scrape.PageExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

/** Ricontrolla i prezzi di tutti i prodotti seguiti e manda le notifiche. */
class PriceCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext.app
        val extractor = PageExtractor(applicationContext)
        val products = app.repository.allForCheck()
        val start = SystemClock.elapsedRealtime()

        for ((i, p) in products.withIndex()) {
            if (isStopped) break
            // WorkManager concede circa 10 minuti: quello che resta lo fa il giro successivo
            if (SystemClock.elapsedRealtime() - start > 8 * 60_000L) break
            setProgress(workDataOf(KEY_DONE to i, KEY_TOTAL to products.size))
            var result: ExtractResult? = null
            try {
                result = extractor.extract(p.url, p.selector)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // pagina che manda in errore la WebView: si segna come non raggiungibile
            }
            if (isStopped) break
            val event = app.repository.applyCheck(p.id, result)
            if (event != null) Notifier.notify(applicationContext, app.settings, event)
            delay(800)
        }
        return Result.success()
    }

    companion object {
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
    }
}

object Scheduler {
    private const val PERIODIC = "price-check-periodic"
    const val MANUAL = "price-check-manual"

    private val network = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun schedule(context: Context, hours: Int, replace: Boolean) {
        val request = PeriodicWorkRequestBuilder<PriceCheckWorker>(hours.toLong(), TimeUnit.HOURS)
            .setConstraints(network)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC,
            if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun checkAllNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<PriceCheckWorker>()
            .setConstraints(network)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(MANUAL, ExistingWorkPolicy.KEEP, request)
    }
}
