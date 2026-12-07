package com.pro.aifitnesstracker.data.foodscan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Photos for the food scanner. A phone photo is 3–12 MB; the analyzer needs far less, so
 * photos are scaled down before upload (much faster on mobile data) and old ones are removed
 * from the cache instead of piling up.
 */
internal object ScanImages {
    /** Longest side sent to the server, in pixels. */
    private const val MaxSide = 1600
    private const val JpegQuality = 85
    private const val KeepMillis = 24 * 60 * 60 * 1000L
    private val prefixes = listOf("food_scan_", "food_gallery_", "food_upload_")

    /** Copies a picked photo into the app cache. Runs off the main thread. */
    suspend fun copyToCache(context: Context, uri: Uri): File? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        try {
            deleteOld(app.cacheDir)
            val extension = app.contentResolver.getType(uri)
                ?.substringAfter('/')
                ?.filter { it.isLetterOrDigit() }
                ?.ifBlank { null }
                ?: "jpg"
            val outFile = File(app.cacheDir, "food_gallery_${System.currentTimeMillis()}.$extension")
            val copied = app.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            }
            if (copied == null) null else outFile
        } catch (_: Exception) {
            null
        }
    }

    /**
     * A smaller JPEG copy of [source] for upload, turned upright. Returns [source] itself
     * when it cannot be read as a picture (the server then answers with its own error).
     * Call from a background thread.
     */
    fun shrinkForUpload(source: File): File {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(source.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return source

            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MaxSide) sample *= 2
            val decoded = BitmapFactory.decodeFile(
                source.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return source

            val longest = maxOf(decoded.width, decoded.height)
            val scale = if (longest > MaxSide) MaxSide.toFloat() / longest else 1f
            val matrix = Matrix().apply {
                postScale(scale, scale)
                postRotate(rotationOf(source))
            }
            val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (upright !== decoded) decoded.recycle()

            val out = File(source.parentFile, "food_upload_${System.currentTimeMillis()}.jpg")
            FileOutputStream(out).use { upright.compress(Bitmap.CompressFormat.JPEG, JpegQuality, it) }
            upright.recycle()
            out
        } catch (_: Exception) {
            source
        } catch (_: OutOfMemoryError) {
            source
        }
    }

    private fun rotationOf(file: File): Float =
        when (
            runCatching {
                ExifInterface(file.absolutePath)
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

    /** Removes scan photos older than a day. */
    fun deleteOld(cacheDir: File) {
        val cutoff = System.currentTimeMillis() - KeepMillis
        cacheDir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff && prefixes.any { file.name.startsWith(it) }) {
                file.delete()
            }
        }
    }
}
