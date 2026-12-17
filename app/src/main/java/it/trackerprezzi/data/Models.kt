package it.trackerprezzi.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "products", indices = [Index(value = ["url"], unique = true)])
data class Product(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val imageUrl: String?,
    val store: String,
    val currency: String,
    val currentPrice: Double?,
    val previousPrice: Double?,
    val initialPrice: Double?,
    val lowestPrice: Double?,
    val highestPrice: Double?,
    val targetPrice: Double?,
    /** Selettore CSS scelto toccando il prezzo sulla pagina; null = rilevamento automatico. */
    val selector: String?,
    val available: Boolean?,
    val addedAt: Long,
    val lastChecked: Long?,
    val lastChange: Long?,
    val lastError: String?,
    val notify: Boolean = true,
)

@Entity(tableName = "price_points", indices = [Index("productId")])
data class PricePoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val price: Double,
    val timestamp: Long,
    val available: Boolean?,
)

/** Cosa e' successo in un controllo, per decidere se mandare una notifica. */
sealed class CheckEvent(val product: Product) {
    class Drop(product: Product, val oldPrice: Double) : CheckEvent(product)
    class Target(product: Product, val oldPrice: Double?) : CheckEvent(product)
    class Restock(product: Product) : CheckEvent(product)
}
