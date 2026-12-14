package com.wusper.floatpet.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.webkit.MimeTypeMap
import com.wusper.floatpet.model.MediaType
import com.wusper.floatpet.model.ResolutionPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object MediaStorageHelper {

    data class ImportedMedia(
        val localPath: String,
        val mediaType: MediaType,
    )

    suspend fun importMediaFromUri(
        context: Context,
        uri: Uri,
    ): ImportedMedia? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)?.lowercase() ?: ""
        val isVideo = mime.startsWith("video/")
        val mediaType = if (isVideo) MediaType.VIDEO else MediaType.IMAGE
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
            ?: if (isVideo) "mp4" else "png"

        val dir = File(context.filesDir, "pets").apply { mkdirs() }
        val outFile = File(dir, "pet_${UUID.randomUUID()}.$ext")
        try {
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            ImportedMedia(outFile.absolutePath, mediaType)
        } catch (_: Exception) {
            outFile.delete()
            null
        }
    }

    suspend fun saveCutoutBitmap(
        context: Context,
        bitmap: Bitmap,
    ): String? = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "cutouts").apply { mkdirs() }
        val outFile = File(dir, "cutout_${UUID.randomUUID()}.png")
        try {
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            outFile.absolutePath
        } catch (_: Exception) {
            outFile.delete()
            null
        }
    }

    fun decodeBitmapForResolution(
        path: String,
        preset: ResolutionPreset,
    ): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        val maxDim = preset.maxDimension
        var sampleSize = 1
        if (maxDim > 0) {
            val longest = maxOf(srcW, srcH)
            while (longest / (sampleSize * 2) >= maxDim) {
                sampleSize *= 2
            }
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(path, decodeOpts) ?: return null
        if (maxDim <= 0) return decoded

        val longest = maxOf(decoded.width, decoded.height)
        if (longest <= maxDim) return decoded
        val scale = maxDim.toFloat() / longest.toFloat()
        val dstW = (decoded.width * scale).toInt().coerceAtLeast(1)
        val dstH = (decoded.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, dstW, dstH, true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    fun loadThumbnail(path: String, mediaType: MediaType, maxSize: Int = 360): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return if (mediaType == MediaType.VIDEO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(path)
                val frame = retriever.getFrameAtTime(0)
                if (frame != null && maxOf(frame.width, frame.height) > maxSize) {
                    val scale = maxSize.toFloat() / maxOf(frame.width, frame.height).toFloat()
                    val scaled = Bitmap.createScaledBitmap(
                        frame,
                        (frame.width * scale).toInt().coerceAtLeast(1),
                        (frame.height * scale).toInt().coerceAtLeast(1),
                        true,
                    )
                    if (scaled !== frame) frame.recycle()
                    scaled
                } else {
                    frame
                }
            } catch (_: Exception) {
                null
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (longest / (sample * 2) >= maxSize) sample *= 2
            BitmapFactory.decodeFile(
                path,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            )
        }
    }
}
