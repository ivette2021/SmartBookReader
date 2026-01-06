package com.ihiviko.smartbookreader

import android.graphics.Rect

data class WordBoundingBox(
    val text: String,
    val rect: Rect // Las coordenadas (x, y, width, height) de la palabra en la imagen original
)