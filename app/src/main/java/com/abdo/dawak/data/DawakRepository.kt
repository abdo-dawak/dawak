package com.abdo.dawak.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The one door to the data: the shipped read-only index for the medicines, Room for what the
 * user owns. Both are local; there is no network anywhere in this app.
 */
class DawakRepository(context: Context) {

    private val app = context.applicationContext
    private val toggleLock = kotlinx.coroutines.sync.Mutex()
    val index = DrugIndex(app)
    private val dao = UserDatabase.get(app).dao()

    fun favoriteKeys(): Flow<List<String>> = dao.favoriteKeys()

    /** A star that cannot be read is shown as not set: better than taking the screen down. */
    suspend fun isFavorite(key: String): Boolean =
        withContext(Dispatchers.IO) { runCatching { dao.isFavorite(key) }.getOrDefault(false) }

    /**
     * Returns the new state of the star. Two quick taps arrive as two coroutines: the lock makes
     * the read and the write one step, so the second tap sees what the first one wrote.
     */
    suspend fun toggleFavorite(key: String): Boolean = withContext(Dispatchers.IO) {
        if (key.isEmpty()) return@withContext false
        // a full disk or a broken user.db must not close the app: the star stays as it was
        runCatching {
            toggleLock.withLock {
                if (dao.isFavorite(key)) {
                    dao.remove(key)
                    false
                } else {
                    dao.add(FavoriteEntity(key, System.currentTimeMillis()))
                    true
                }
            }
        }.getOrElse {
            runCatching { dao.isFavorite(key) }.getOrDefault(false)
        }
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        runCatching { dao.clearSearchHistory() }
        Unit
    }

    suspend fun searchHistoryCount(): Int =
        withContext(Dispatchers.IO) { runCatching { dao.historyCount() }.getOrDefault(0) }

    suspend fun search(query: String, favoritesOnly: Boolean): List<Drug> =
        withContext(Dispatchers.IO) {
            val favKeys = if (favoritesOnly) dao.favoriteKeysNow() else null
            index.search(query, favKeys)
        }

    suspend fun drug(id: Long): Drug? = withContext(Dispatchers.IO) { index.byId(id) }

    suspend fun warning(id: Long): Warning? = withContext(Dispatchers.IO) { index.warning(id) }

    suspend fun clinical(id: Long): Clinical = withContext(Dispatchers.IO) { index.clinical(id) }

    suspend fun ingredients(id: Long): List<Ingredient> = withContext(Dispatchers.IO) { index.ingredients(id) }

    /** Ingredient-level uses for products the EDA publishes no indication for. Empty is an answer. */
    suspend fun ingredientUses(id: Long): List<IngredientUse> = withContext(Dispatchers.IO) { index.ingredientUses(id) }

    suspend fun logSearch(q: String) = withContext(Dispatchers.IO) {
        if (q.isNotBlank()) runCatching { dao.logSearch(q.trim(), System.currentTimeMillis()) }
        Unit
    }

    /**
     * The opening screen reads this at every launch, so a failure here would be a launch-time
     * crash loop: an unreadable history is shown as an empty one instead.
     */
    suspend fun recentSearches(): List<String> =
        withContext(Dispatchers.IO) { runCatching { dao.recentSearches() }.getOrDefault(emptyList()) }

    suspend fun count(): Int = withContext(Dispatchers.IO) { index.count() }

    suspend fun clinicalCount(): Int = withContext(Dispatchers.IO) { index.clinicalCount() }
}
