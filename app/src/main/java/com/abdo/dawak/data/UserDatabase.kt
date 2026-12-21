package com.abdo.dawak.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "favorites")
data class FavoriteEntity(@PrimaryKey val key: String, val added: Long)

@Entity(tableName = "search_history")
data class SearchEntity(@PrimaryKey val query: String, val at: Long)

@Dao
interface UserDao {
    @Query("SELECT key FROM favorites ORDER BY added DESC")
    fun favoriteKeys(): Flow<List<String>>

    @Query("SELECT key FROM favorites ORDER BY added DESC")
    suspend fun favoriteKeysNow(): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE key = :key)")
    suspend fun isFavorite(key: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(f: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE key = :key")
    suspend fun remove(key: String)

    @Query("INSERT OR REPLACE INTO search_history(query, at) VALUES(:q, :at)")
    suspend fun logSearch(q: String, at: Long)

    @Query("SELECT query FROM search_history ORDER BY at DESC LIMIT 20")
    suspend fun recentSearches(): List<String>

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    @Query("SELECT count(*) FROM search_history")
    suspend fun historyCount(): Int
}

@Database(entities = [FavoriteEntity::class, SearchEntity::class], version = 2, exportSchema = true)
abstract class UserDatabase : RoomDatabase() {
    abstract fun dao(): UserDao

    companion object {
        @Volatile private var db: UserDatabase? = null

        /**
         * 1 -> 2: favourites stop being row numbers and become the product's own key.
         *
         * The old rows are translated through the shipped index while it is still on disk: each
         * stored id is looked up and replaced by the key of that product. A favourite whose
         * product is no longer in the index is dropped, which is the only honest thing to do -
         * keeping the number would put the star on whatever product inherits that row.
         */
        fun migration(context: Context) = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS favorites_new (key TEXT NOT NULL PRIMARY KEY, added INTEGER NOT NULL)")
                val local = try {
                    DrugIndex(context)
                } catch (e: Exception) {
                    null
                }
                // translating the old rows is a courtesy, not a condition: if the index or the old
                // table is not what we expect the migration must still finish, because a failed
                // migration fails every later open of this database
                try {
                    val index = local?.open()
                    if (index != null) {
                        db.query("SELECT drugId, added FROM favorites").use { c ->
                            while (c.moveToNext()) {
                                val id = c.getLong(0)
                                val added = c.getLong(1)
                                index.rawQuery("SELECT key FROM drugs WHERE id = ?", arrayOf(id.toString())).use { k ->
                                    if (k.moveToNext()) {
                                        val key = k.getString(0)
                                        if (!key.isNullOrEmpty()) {
                                            db.execSQL("INSERT OR REPLACE INTO favorites_new (key, added) VALUES (?, ?)", arrayOf(key, added))
                                        }
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    // nothing translated: those favourites are lost, the app still opens
                } finally {
                    try { local?.closeForTest() } catch (_: Exception) {}
                }
                db.execSQL("DROP TABLE favorites")
                db.execSQL("ALTER TABLE favorites_new RENAME TO favorites")
            }
        }

        fun get(context: Context): UserDatabase {
            db?.let { return it }
            synchronized(this) {
                db?.let { return it }
                val made = Room.databaseBuilder(context.applicationContext, UserDatabase::class.java, "user.db")
                    .addMigrations(migration(context.applicationContext))
                    .build()
                db = made
                return made
            }
        }

        @Synchronized fun closeForTest() {
            try { db?.close() } catch (_: Exception) {}
            db = null
        }
    }
}
