package com.ihiviko.smartbookreader

import androidx.room.*
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.flow.Flow

// --- ENTITIES ---
@Entity(tableName = "dictionary")
data class WordEntity(@PrimaryKey val word: String, val translation: String, val definition: String, val type: String = "noun")

@Entity(tableName = "lemmas")
data class LemmaEntity(@PrimaryKey val form: String, val root: String)

@Entity(tableName = "highlights")
data class HighlightEntity(@PrimaryKey val word: String, val note: String = "", val timestamp: Long = 0L)

// --- DAOS ---
@Dao
interface WordDao {
    @Query("SELECT * FROM dictionary WHERE word = :term LIMIT 1")
    suspend fun getDefinition(term: String): WordEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(words: List<WordEntity>)
    @Query("SELECT COUNT(*) FROM dictionary")
    suspend fun getCount(): Int
}

@Dao
interface LemmaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(lemmas: List<LemmaEntity>)
    @Query("SELECT root FROM lemmas WHERE form = :input LIMIT 1")
    suspend fun getRoot(input: String): String?
    @Query("SELECT COUNT(*) FROM lemmas")
    suspend fun getCount(): Int
}

@Dao
interface HighlightDao {
    @Query("SELECT * FROM highlights")
    fun getAllHighlights(): Flow<List<HighlightEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(highlight: HighlightEntity)
    @Query("DELETE FROM highlights WHERE word = :word")
    suspend fun delete(word: String)
}

// --- DATABASE ---
@Database(entities = [WordEntity::class, LemmaEntity::class, HighlightEntity::class], version = 3, exportSchema = false)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun wordDao(): WordDao
    abstract fun lemmaDao(): LemmaDao
    abstract fun highlightDao(): HighlightDao
}

// Esto le dice a Room: "Cada plataforma me dará su constructor"
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase>

// Esta función es la que llamaremos desde UI para obtener la BD
fun getRoomDatabase(builder: RoomDatabase.Builder<AppDatabase>): AppDatabase {
    return builder
        .setDriver(BundledSQLiteDriver()) // Driver universal para KMP
        .fallbackToDestructiveMigration(true)
        .build()
}