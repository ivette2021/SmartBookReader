package com.ihiviko.smartbookreader

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

class TextRecognitionAnalyzer {

    // Inicializamos el reconocedor
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun analyze(bitmap: Bitmap): List<WordBoundingBox> {
        val image = InputImage.fromBitmap(bitmap, 0)

        return try {
            // .await() convierte la tarea asíncrona de Google en código secuencial de Kotlin
            val result = recognizer.process(image).await()

            val wordList = mutableListOf<WordBoundingBox>()

            // Recorremos la jerarquía: Bloques -> Líneas -> Elementos (Palabras)
            // Al funcionar el await(), 'result' ya sabe que es de tipo 'Text' y los errores de iterador desaparecen
            for (block in result.textBlocks) {
                for (line in block.lines) {
                    for (element in line.elements) {
                        // Verificamos que el boundingBox no sea nulo
                        element.boundingBox?.let { rect ->
                            wordList.add(WordBoundingBox(element.text, rect))
                        }
                    }
                }
            }
            wordList
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }
}