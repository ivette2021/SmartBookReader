package com.ihiviko.smartbookreader

data class WordBoundingBox(
    val text: String,
    val rect: MyRect
)

data class MyRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    fun width() = right - left
    fun height() = bottom - top
}
