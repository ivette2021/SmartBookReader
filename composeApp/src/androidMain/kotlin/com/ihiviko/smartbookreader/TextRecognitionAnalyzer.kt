package com.ihiviko.smartbookreader

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import kotlin.text.iterator

class TextRecognitionAnalyzer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun analyze(bitmap: Bitmap): List<WordBoundingBox> {
        val image = InputImage.fromBitmap(bitmap, 0)

        return try {
            val result = recognizer.process(image).await()
            val wordList = mutableListOf<WordBoundingBox>()

            for (block in result.textBlocks) {
                for (line in block.lines) {
                    for (element in line.elements) {
                        // 1. Obtenemos el Rect de Android (Google ML Kit)
                        val androidRect = element.boundingBox

                        if (androidRect != null) {
                            // 2. CREAMOS UN MyRect (Nuestro tipo compartido)
                            // Usamos las coordenadas del Rect de Android
                            val sharedRect = MyRect(
                                left = androidRect.left,
                                top = androidRect.top,
                                right = androidRect.right,
                                bottom = androidRect.bottom
                            )
                            // 3. Ahora sí coinciden los tipos
                            wordList.add(WordBoundingBox(element.text, sharedRect))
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