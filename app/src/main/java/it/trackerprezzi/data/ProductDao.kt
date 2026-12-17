package it.trackerprezzi.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<Product>>

    @Query("SELECT * FROM products WHERE id = :id")
    fun observe(id: Long): Flow<Product?>

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun get(id: Long): Product?

    /** Prima i prodotti controllati da piu' tempo, cosi' se un giro si interrompe il successivo riparte da li'. */
    @Query("SELECT * FROM products ORDER BY COALESCE(lastChecked, 0) ASC")
    suspend fun allByStaleness(): List<Product>

    @Query("SELECT * FROM products WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): Product?

    @Insert
    suspend fun insert(product: Product): Long

    @Update
    suspend fun update(product: Product)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteProduct(id: Long)

    @Query("DELETE FROM price_points WHERE productId = :id")
    suspend fun deletePoints(id: Long)

    @Insert
    suspend fun insertPoint(point: PricePoint)

    @Query("SELECT * FROM price_points WHERE productId = :id ORDER BY timestamp ASC")
    fun observePoints(id: Long): Flow<List<PricePoint>>
}
