import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import com.ihiviko.smartbookreader.AppDatabase
import com.ihiviko.smartbookreader.HighlightEntity
import com.ihiviko.smartbookreader.LemmaEntity
import com.ihiviko.smartbookreader.R
import com.ihiviko.smartbookreader.WordEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader

// 1. MODELOS DE DATOS
// Para leer tu JSON específico (Sopa de Letras)
data class RawJsonEntry(
    @SerializedName("word") val word: String?,
    @SerializedName("translation") val translation: String?,
    @SerializedName("example_1") val example_1: String?,
    @SerializedName("example_translation_1") val example_translation_1: String?
)

// Lo que devuelve la app a la pantalla
data class DictionaryResult(
    val translation: String,
    val definition: String
)

// 2. EL REPOSITORIO (Carga los datos)
class DictionaryRepository(private val context: Context) {
    private val db = AppDatabase.getDatabase(context)
    private val wordDao = db.wordDao()
    private val lemmaDao = db.lemmaDao()
    private val highlightDao = db.highlightDao()
    // Exponer el flujo de destacados para la UI
    val allHighlights = highlightDao.getAllHighlights()

    init {
        CoroutineScope(Dispatchers.IO).launch {
            // Cargar Lemas si está vacío
            if (lemmaDao.getCount() == 0) {
                loadLemmasTxt()
            }
        }
    }
    private suspend fun loadLemmasTxt() {
        try {
            val inputStream = context.resources.openRawResource(R.raw.lemmas)
            val reader = BufferedReader(InputStreamReader(inputStream))
            val lemmaList = mutableListOf<LemmaEntity>()

            reader.forEachLine { line ->
                // Dividimos por espacio o tabulación
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 2) {
                    val root = parts[0].trim().lowercase()
                    val form = parts[1].trim().lowercase()

                    // "form" es la clave (ej: abandoned), "root" es el destino (ej: abandon)
                    lemmaList.add(LemmaEntity(form = form, root = root))
                }
            }
            // Insertamos en la base de datos
            lemmaDao.insertAll(lemmaList)
            println("Lemas cargados correctamente: ${lemmaList.size}")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun lookup(inputWord: String): DictionaryResult {
        // 1. Limpieza: Pasamos a minúsculas y conservamos letras y guiones
        val cleanWord = inputWord.trim().lowercase().filter { it.isLetter() || it == '-' || it == '\'' }
            .replace(Regex("^[^a-z]+|[^a-z]+$"), "")

        if (cleanWord.isEmpty()) return DictionaryResult("Error", "Palabra no válida")

        // 2. MAPEO DE CONTRACCIONES (El OCR a veces falla en el apóstrofe)
        val commonContractions = mapOf(
            "didnt" to "did", "did't" to "did", "didn't" to "did",
            "doesnt" to "does", "doesn't" to "does",
            "wasnt" to "was", "wasn't" to "was",
            "couldnt" to "could", "couldn't" to "could",
            "thats" to "that", "that's" to "that"
        )

        // 3. LÓGICA DE BÚSQUEDA ESCALONADA
        var result = wordDao.getDefinition(cleanWord)
        var note = "" // Aquí guardaremos si es pasado, etc.

        // A. ¿Es una contracción conocida?
        if (result == null && commonContractions.containsKey(cleanWord)) {
            val root = commonContractions[cleanWord]!!
            result = wordDao.getDefinition(root)
            note = "CONTRACCIÓN"
        }

        // B. ¿Es una variación (pasado/plural) según la tabla de Lemas?
        if (result == null) {
            val rootWord = lemmaDao.getRoot(cleanWord)
            if (rootWord != null) {
                result = wordDao.getDefinition(rootWord)
                // Si la palabra original termina en -ed o es irregular conocida:
                note = when {
                    cleanWord.endsWith("ed") -> "PASADO"
                    cleanWord.endsWith("ing") -> "GERUNDIO"
                    else -> "VARIACIÓN"
                }
            }
        }

        // C. Caso especial: British vs American (Recognised -> Recognized)
        if (result == null && cleanWord.endsWith("ised")) {
            result = wordDao.getDefinition(cleanWord.replace("ised", "ize"))
            if (result != null) note = "PASADO (UK)"
        }

        return if (result != null) {
            val cleanTranslation = result.translation
                .split(Regex("[,;|/]")).map { it.trim().lowercase() }
                .distinct().joinToString(" | ")

            DictionaryResult(
                translation = cleanTranslation,
                // Agregamos la nota al inicio de la definición para que la UI la lea
                definition = if (note.isNotEmpty()) "[$note] ${result.definition}" else result.definition
            )
        } else {
            // CORREGIDO: "heno" -> "encontrado"
            DictionaryResult("No encontrado", "No se encontró definición para: $cleanWord")
        }
    }

    suspend fun saveHighlight(word: String, note: String) {
        highlightDao.insert(HighlightEntity(word.lowercase().trim(), note))
    }

    suspend fun removeHighlight(word: String) {
        highlightDao.delete(word.lowercase().trim())
    }
}

// 3. EL OBJETO SIMULADOR (ESTE ES EL QUE TE FALTABA PARA QUE COMPILE)
object DictionarySimulator {
    lateinit var repo: DictionaryRepository

    fun init(context: Context) {
        repo = DictionaryRepository(context)
    }

    suspend fun getDefinitionAsync(word: String): DictionaryResult {
        // Verificamos que se haya inicializado para evitar crasheos
        if (!::repo.isInitialized) {
            return DictionaryResult("Error", "Base de datos no inicializada")
        }
        return repo.lookup(word)
    }
}