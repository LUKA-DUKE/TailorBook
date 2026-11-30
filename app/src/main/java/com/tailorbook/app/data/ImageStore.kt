package com.tailorbook.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saves photos in app-private storage (filesDir/photos), downscaled to 1280 px and
 * compressed to about 200 KB or less. Photos never appear in the phone gallery.
 */
@Singleton
class ImageStore @Inject constructor(@ApplicationContext private val context: Context) {
    val photosDir: File get() = File(context.filesDir, "photos").apply { mkdirs() }

    /** A FileProvider URI the camera app can write into. */
    fun newCameraUri(): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "capture.jpg")
        if (file.exists()) file.delete()
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun import(uri: Uri, maxEdge: Int = 1280, maxBytes: Int = 200 * 1024): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0) return@runCatching null

            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.RGB_565 }
            var bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@runCatching null

            val rotation = resolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f

            val scale = maxEdge.toFloat() / maxOf(bmp.width, bmp.height)
            if (scale < 1f || rotation != 0f) {
                val m = Matrix().apply {
                    if (scale < 1f) postScale(scale, scale)
                    if (rotation != 0f) postRotate(rotation)
                }
                val scaled = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                if (scaled != bmp) bmp.recycle()
                bmp = scaled
            }

            var quality = 80
            var bytes: ByteArray
            do {
                val bos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, quality, bos)
                bytes = bos.toByteArray()
                quality -= 10
            } while (bytes.size > maxBytes && quality >= 30)
            bmp.recycle()

            // Write to a temp file, then rename, so a power cut never leaves half a photo.
            val name = UUID.randomUUID().toString() + ".jpg"
            val tmp = File(photosDir, "$name.tmp")
            tmp.outputStream().use { it.write(bytes); it.fd.sync() }
            val dest = File(photosDir, name)
            if (!tmp.renameTo(dest)) { tmp.delete(); return@runCatching null }
            name
        }.getOrNull()
    }

    fun file(name: String?): File? = name?.let { File(photosDir, it) }?.takeIf { it.exists() }

    fun delete(name: String?) { name?.let { File(photosDir, it).delete() } }

    /** Decodes a small thumbnail for lists. */
    fun thumbnail(name: String?, targetPx: Int): Bitmap? {
        val f = file(name) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetPx) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Removes photos no record points at (left over from cancelled entries). */
    fun cleanOrphans(keep: Set<String>) {
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        photosDir.listFiles()?.forEach { f ->
            if ((f.name !in keep && f.lastModified() < cutoff) || f.name.endsWith(".tmp")) f.delete()
        }
    }

    fun totalBytes(): Long = photosDir.listFiles()?.sumOf { it.length() } ?: 0L
}
