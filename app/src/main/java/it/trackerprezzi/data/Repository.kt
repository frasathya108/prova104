package it.trackerprezzi.data

import it.trackerprezzi.scrape.ExtractResult
import it.trackerprezzi.scrape.UrlUtils
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class Repository(private val dao: ProductDao) {

    val products: Flow<List<Product>> = dao.observeAll()

    fun product(id: Long): Flow<Product?> = dao.observe(id)

    fun points(id: Long): Flow<List<PricePoint>> = dao.observePoints(id)

    suspend fun get(id: Long): Product? = dao.get(id)

    suspend fun findByUrl(url: String): Product? = dao.findByUrl(UrlUtils.normalize(url))

    suspend fun allForCheck(): List<Product> = dao.allByStaleness()

    /** Aggiunge un prodotto (o aggiorna quello gia' seguito con lo stesso link). Ritorna l'id. */
    suspend fun add(result: ExtractResult, title: String, selector: String?, target: Double?): Long {
        val url = UrlUtils.normalize(result.url)
        val price = result.price
        val cleanTitle = title.trim().ifBlank { result.title.ifBlank { UrlUtils.storeName(url) } }
        dao.findByUrl(url)?.let { existing ->
            dao.update(
                existing.copy(
                    title = cleanTitle,
                    selector = selector ?: existing.selector,
                    targetPrice = target ?: existing.targetPrice,
                )
            )
            return existing.id
        }
        val now = System.currentTimeMillis()
        val id = dao.insert(
            Product(
                url = url,
                title = cleanTitle,
                imageUrl = result.image.ifBlank { null },
                store = UrlUtils.storeName(url),
                currency = result.currency.ifBlank { "EUR" }.uppercase(),
                currentPrice = price,
                previousPrice = null,
                initialPrice = price,
                lowestPrice = price,
                highestPrice = price,
                targetPrice = target,
                selector = selector,
                available = result.available,
                addedAt = now,
                lastChecked = now,
                lastChange = now,
                lastError = null,
            )
        )
        if (price != null) dao.insertPoint(PricePoint(productId = id, price = price, timestamp = now, available = result.available))
        return id
    }

    /**
     * Salva il risultato di un controllo e ritorna l'evento da notificare, se c'e'.
     * Rilegge il prodotto dal database cosi' non sovrascrive modifiche fatte nel frattempo dall'utente.
     */
    suspend fun applyCheck(productId: Long, result: ExtractResult?): CheckEvent? {
        val p = dao.get(productId) ?: return null
        val now = System.currentTimeMillis()
        val price = result?.price

        if (result == null || price == null) {
            val outOfStock = result?.available == false
            val error = when {
                outOfStock -> null
                result == null -> "Pagina non raggiungibile"
                result.blocked -> "Il sito ha chiesto una verifica: apri il prodotto nell'app una volta"
                result.selectorMissing -> "La pagina è cambiata: tocca di nuovo il prezzo"
                else -> "Prezzo non trovato"
            }
            dao.update(p.copy(lastChecked = now, lastError = error, available = result?.available ?: p.available))
            if (outOfStock && p.available != false) {
                dao.insertPoint(PricePoint(productId = p.id, price = p.currentPrice ?: return null, timestamp = now, available = false))
            }
            return null
        }

        val old = p.currentPrice
        val changed = old == null || abs(price - old) >= 0.005
        val availabilityChanged = result.available != null && result.available != p.available
        if (changed || availabilityChanged) {
            dao.insertPoint(PricePoint(productId = p.id, price = price, timestamp = now, available = result.available))
        }
        val updated = p.copy(
            currentPrice = price,
            previousPrice = if (changed && old != null) old else p.previousPrice,
            initialPrice = p.initialPrice ?: price,
            lowestPrice = min(p.lowestPrice ?: price, price),
            highestPrice = max(p.highestPrice ?: price, price),
            available = result.available ?: p.available,
            title = p.title.ifBlank { result.title },
            imageUrl = p.imageUrl ?: result.image.ifBlank { null },
            currency = result.currency.ifBlank { p.currency }.uppercase(),
            lastChecked = now,
            lastChange = if (changed) now else p.lastChange,
            lastError = null,
        )
        dao.update(updated)

        val target = p.targetPrice
        val hitTarget = target != null && price <= target + 0.0001 && (old == null || old > target + 0.0001)
        val dropped = old != null && price < old - 0.005
        val restocked = p.available == false && result.available == true
        return when {
            hitTarget -> CheckEvent.Target(updated, old)
            dropped -> CheckEvent.Drop(updated, old!!)
            restocked -> CheckEvent.Restock(updated)
            else -> null
        }
    }

    suspend fun setTarget(id: Long, target: Double?) {
        dao.get(id)?.let { dao.update(it.copy(targetPrice = target)) }
    }

    suspend fun setNotify(id: Long, enabled: Boolean) {
        dao.get(id)?.let { dao.update(it.copy(notify = enabled)) }
    }

    suspend fun setSelector(id: Long, selector: String?) {
        dao.get(id)?.let { dao.update(it.copy(selector = selector, lastError = null)) }
    }

    suspend fun rename(id: Long, title: String) {
        if (title.isBlank()) return
        dao.get(id)?.let { dao.update(it.copy(title = title.trim())) }
    }

    suspend fun delete(id: Long) {
        dao.deletePoints(id)
        dao.deleteProduct(id)
    }
}
