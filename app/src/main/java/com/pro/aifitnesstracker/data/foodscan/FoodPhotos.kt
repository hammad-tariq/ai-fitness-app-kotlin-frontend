package com.pro.aifitnesstracker.data.foodscan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.pro.aifitnesstracker.util.rethrowIfCancellation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Photos taken or picked for a food scan. They live in their own cache folder, are cleaned
 * up when the scan screen closes, and are shrunk before upload: a phone photo is often
 * 3–10 MB, while the analyzer needs far less than that.
 */
object FoodPhotos {
    private const val TAG = "FoodPhotos"
    private const val DirName = "food_scan"
    /** Longest side of the uploaded image, in pixels. */
    private const val MaxUploadSide = 1280
    private const val JpegQuality = 85

    private fun dir(context: Context): File = File(context.cacheDir, DirName).apply { mkdirs() }

    /** File for a new camera capture. */
    fun newCaptureFile(context: Context): File =
        File(dir(context), "capture_${System.currentTimeMillis()}.jpg")

    /** Copies a picked image (which may be stored in the cloud) into the scan folder. */
    suspend fun copyToScanFolder(context: Context, uri: Uri): File? = withContext(Dispatchers.IO) {
        try {
            val extension = context.contentResolver.getType(uri)?.substringAfter('/') ?: "jpg"
            val outFile = File(dir(context), "picked_${System.currentTimeMillis()}.$extension")
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            }
            if (copied == null) null else outFile
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            Log.w(TAG, "Could not copy the picked photo", e)
            null
        }
    }

    /**
     * An upright JPEG of [source] at most [MaxUploadSide] pixels on its longest side, or
     * [source] itself when it can't be decoded (e.g. HEIC on Android 8 and older).
     */
    suspend fun prepareUpload(context: Context, source: File): File = withContext(Dispatchers.IO) {
        try {
            shrink(source, File(dir(context), "upload_${System.currentTimeMillis()}.jpg")) ?: source
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            Log.w(TAG, "Could not shrink the photo; uploading the original", e)
            source
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "Not enough memory to shrink the photo; uploading the original", e)
            source
        }
    }

    /** Deletes scan photos older than [olderThanMillis] (0 = all), including older app versions' files. */
    suspend fun clear(context: Context, olderThanMillis: Long = 0L) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - olderThanMillis
        dir(context).listFiles()?.forEach { if (it.lastModified() <= cutoff) it.delete() }
        // Earlier versions saved scan photos straight into the cache folder.
        context.cacheDir.listFiles { file ->
            file.isFile && (file.name.startsWith("food_scan_") || file.name.startsWith("food_gallery_"))
        }?.forEach { it.delete() }
    }

    /** Deletes one upload file made by [prepareUpload] (not the photo it was made from). */
    suspend fun deleteUpload(upload: File, source: File) = withContext(Dispatchers.IO) {
        if (upload != source) upload.delete()
    }

    private fun shrink(source: File, target: File): File? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        // Decode at a power-of-two reduction first, so a 50 MP photo never sits in memory whole.
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MaxUploadSide) sample *= 2
        val decoded = BitmapFactory.decodeFile(
            source.path,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null

        val scale = (MaxUploadSide.toFloat() / max(decoded.width, decoded.height)).coerceAtMost(1f)
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotationDegrees(source).toFloat())
        }
        val output = if (matrix.isIdentity) {
            decoded
        } else {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        }
        val outputSize = "${output.width}x${output.height}"
        try {
            FileOutputStream(target).use { output.compress(Bitmap.CompressFormat.JPEG, JpegQuality, it) }
        } finally {
            if (output !== decoded) output.recycle()
            decoded.recycle()
        }
        Log.d(TAG, "Upload photo ${source.length() / 1024} KB -> ${target.length() / 1024} KB ($outputSize)")
        return target
    }

    /** Camera photos are often stored sideways with an EXIF note saying how to turn them. */
    private fun rotationDegrees(file: File): Int =
        try {
            when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: Exception) {
            0
        }
}
