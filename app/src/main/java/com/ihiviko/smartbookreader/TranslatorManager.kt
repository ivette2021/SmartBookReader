package com.ihiviko.smartbookreader

import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

class TranslatorManager {
    // Configuración: De Inglés a Español
    private val options = TranslatorOptions.Builder()
        .setSourceLanguage(TranslateLanguage.ENGLISH)
        .setTargetLanguage(TranslateLanguage.SPANISH)
        .build()

    private val translator = Translation.getClient(options)

    suspend fun translate(text: String): String {
        return try {
            // Se asegura de que el modelo esté descargado (solo la primera vez ocupa internet)
            translator.downloadModelIfNeeded().await()
            // Traduce el texto
            translator.translate(text).await()
        } catch (e: Exception) {
            text // Si falla, devuelve el original
        }
    }
}