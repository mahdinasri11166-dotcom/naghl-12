package com.offlineshare.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.max

/**
 * Memory-safe image decode with inSampleSize to avoid OOM on large photos.
 */
object ImageDecode {

    fun decodeUri(
        context: Context,
        uri: Uri,
        maxSide: Int = 1920,
        preferredConfig: Bitmap.Config = Bitmap.Config.RGB_565
    ): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null
            val sample = sampleSize(w, h, maxSide)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = preferredConfig
                inJustDecodeBounds = false
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        } catch (t: Throwable) {
            AppLog.w(AppLog.Cat.MEDIA, "decodeUri: ${t.message}", t)
            null
        }
    }

    fun decodeFile(file: File, maxSide: Int = 1920): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val sample = sampleSize(bounds.outWidth, bounds.outHeight, maxSide)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * Decode a bitmap from an InputStream with a max side cap.
     * Used by FilePreviewActivity and RemotePcActivity.
     */
    fun decodeStream(input: InputStream, maxSide: Int = 1920): Bitmap? {
        return try {
            // Buffer the stream once because we need to read it twice
            // (first for bounds, second for actual decode).
            val bytes = input.readBytes()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null
            val sample = sampleSize(w, h, maxSide)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
                inJustDecodeBounds = false
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * Max side length for full-screen image decoding based on the device display.
     * Used by FilePreviewActivity and RemotePcActivity.
     */
    fun screenMaxSide(context: Context): Int {
        return try {
            val dm = context.resources.displayMetrics
            max(dm.widthPixels, dm.heightPixels).coerceAtLeast(1024)
        } catch (_: Throwable) {
            1920
        }
    }

    fun sampleSize(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        val longest = max(width, height)
        while (longest / sample > maxSide) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    /** Compress bitmap to JPEG file without holding extra large copies longer than needed. */
    fun writeJpeg(bitmap: Bitmap, out: File, quality: Int = 90): Boolean {
        return try {
            FileOutputStream(out).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 100), fos)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun free(bitmap: Bitmap?) {
        try {
            if (bitmap != null && !bitmap.isRecycled) bitmap.recycle()
        } catch (_: Throwable) {
        }
    }
}
