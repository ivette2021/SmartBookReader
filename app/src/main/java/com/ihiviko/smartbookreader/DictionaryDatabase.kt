package com.ihiviko.smartbookreader

import android.content.Context
import androidx.room.*

// 1. Tabla Diccionario (Ya la tenías)
@Entity(tableName = "dictionary")
data class WordEntity(
    @PrimaryKey
    val word: String,
    val translation: String,
    val definition: String,
    val type: String = "noun" // Valor por defecto para que no falle si está vacío
)

// 2. NUEVA: Tabla de Lemas (Conjugaciones)
@Entity(tableName = "lemmas")
data class LemmaEntity(
    @PrimaryKey val form: String, // running
    val root: String              // run
)
//guardar los destacados
@Entity(tableName = "highlights")
data class HighlightEntity(
    @PrimaryKey val word: String, // La palabra es la llave para no repetirla
    val note: String = "",
    val timestamp: Long = System.currentTimeMillis()
)
// 3. DAOs
@Dao
interface WordDao {
    @Query("SELECT * FROM dictionary WHERE word = :term COLLATE NOCASE LIMIT 1")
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

    // Buscamos la raíz de una palabra conjugada
    @Query("SELECT root FROM lemmas WHERE form = :input LIMIT 1")
    suspend fun getRoot(input: String): String?

    @Query("SELECT COUNT(*) FROM lemmas")
    suspend fun getCount(): Int
}

@Dao
interface HighlightDao {
    @Query("SELECT * FROM highlights")
    fun getAllHighlights(): kotlinx.coroutines.flow.Flow<List<HighlightEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(highlight: HighlightEntity)

    @Query("DELETE FROM highlights WHERE word = :word")
    suspend fun delete(word: String)
}

// 4. Base de Datos (Agregamos la nueva entidad y el nuevo DAO)
@Database(entities = [WordEntity::class, LemmaEntity::class, HighlightEntity::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun wordDao(): WordDao
    abstract fun lemmaDao(): LemmaDao
    abstract fun highlightDao(): HighlightDao
    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "my_dictionary.db" // Cambié el nombre para forzar una base nueva y limpia
                )
                    .createFromAsset("database/my_dictionary.db")
                    .fallbackToDestructiveMigration() // Si cambias tablas, borra y crea de nuevo
                    .build().also { instance = it }
            }
        }
    }
}