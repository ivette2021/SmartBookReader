package com.ihiviko.smartbookreader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.InputStream

object ImageUtils {

    fun loadRotatedBitmap(context: Context, uri: Uri): Bitmap? {
        var inputStream: InputStream? = context.contentResolver.openInputStream(uri) ?: return null

        // 1. Decodificar la imagen
        val originalBitmap = BitmapFactory.decodeStream(inputStream)
        inputStream?.close()

        if (originalBitmap == null) return null

        // 2. Leer la orientación EXIF (re-abrimos el stream porque el anterior se consumió)
        inputStream = context.contentResolver.openInputStream(uri) ?: return originalBitmap
        val exifInterface = ExifInterface(inputStream)
        val orientation = exifInterface.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
        inputStream?.close()

        // 3. Calcular los grados de rotación necesarios
        val rotationInDegrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

        // 4. Si no necesita rotación, devolvemos la original
        if (rotationInDegrees == 0) return originalBitmap

        // 5. Rotar el Bitmap
        val matrix = Matrix()
        matrix.postRotate(rotationInDegrees.toFloat())

        return try {
            Bitmap.createBitmap(
                originalBitmap, 0, 0,
                originalBitmap.width, originalBitmap.height,
                matrix, true
            )
        } catch (e: OutOfMemoryError) {
            e.printStackTrace()
            originalBitmap // Si falla la memoria, devolvemos la original aunque esté chueca
        }
    }
    // AGREGA ESTA NUEVA FUNCIÓN:
    fun rotateBitmap(source: Bitmap, angle: Float): Bitmap {
        val matrix = Matrix()
        matrix.postRotate(angle)
        return Bitmap.createBitmap(
            source, 0, 0,
            source.width, source.height,
            matrix, true
        )
    }
}