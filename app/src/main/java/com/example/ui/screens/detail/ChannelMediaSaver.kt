package com.example.ui.screens.detail

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.YouTubeGoApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

object ChannelMediaSaver {

    private const val DOWNLOAD_CHANNEL_ID = "youtube_go_gallery_downloads"
    private const val DOWNLOAD_CHANNEL_NAME = "Yükləmələr"

    data class SaveResult(
        val success: Boolean,
        val savedUri: Uri? = null,
        val message: String
    )

    suspend fun saveImageToGallery(
        context: Context,
        imageUrl: String,
        fileNamePrefix: String,
        titleLabel: String
    ): SaveResult = withContext(Dispatchers.IO) {
        if (imageUrl.isBlank()) {
            return@withContext SaveResult(false, null, "Şəkil ünvanı mövcud deyil.")
        }
        val app = context.applicationContext as YouTubeGoApp
        try {
            val req = Request.Builder()
                .url(imageUrl)
                .get()
                .build()
            val (bytes, contentType) = app.downloader.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext SaveResult(false, null, "Şəkil yüklənə bilmədi (HTTP ${resp.code}).")
                }
                val rawBytes = resp.body?.bytes()
                    ?: return@withContext SaveResult(false, null, "Şəkil məlumatı boşdur.")
                val type = resp.header("Content-Type").orEmpty().lowercase()
                rawBytes to type
            }

            val ext = when {
                contentType.contains("png") -> "png"
                contentType.contains("webp") -> "webp"
                else -> "jpg"
            }
            val mime = when (ext) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }
            val safePrefix = fileNamePrefix
                .replace(Regex("""[^a-zA-Z0-9_-]"""), "_")
                .take(36)
                .ifBlank { "youtube_go" }
            val fileName = "${safePrefix}_${System.currentTimeMillis()}.$ext"

            val savedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/YouTube Go")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext SaveResult(false, null, "Qalereyaya yazmaq mümkün olmadı.")
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                } ?: return@withContext SaveResult(false, null, "Fayl axını açıla bilmədi.")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "YouTube Go"
                )
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { it.write(bytes) }
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DATA, outFile.absolutePath)
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                }
                context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: Uri.fromFile(outFile)
            }

            if (savedUri != null) {
                showDownloadCompleteNotification(
                    context = context,
                    savedUri = savedUri,
                    mimeType = mime,
                    titleLabel = titleLabel,
                    imageBytes = bytes
                )
            }

            SaveResult(
                success = true,
                savedUri = savedUri,
                message = "Qalereyada saxlanıldı"
            )
        } catch (e: Exception) {
            SaveResult(false, null, e.localizedMessage ?: "Şəkil saxlanılarkən xəta baş verdi.")
        }
    }

    private fun showDownloadCompleteNotification(
        context: Context,
        savedUri: Uri,
        mimeType: String,
        titleLabel: String,
        imageBytes: ByteArray
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                DOWNLOAD_CHANNEL_ID,
                DOWNLOAD_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Qalereyaya yüklənən şəkillər haqqında bildirişlər"
            }
            manager.createNotificationChannel(channel)
        }

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(savedUri, mimeType)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            savedUri.hashCode(),
            viewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val previewBitmap = runCatching {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, opts)
        }.getOrNull()

        val builder = NotificationCompat.Builder(context, DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_play)
            .setContentTitle("$titleLabel saxlanıldı")
            .setContentText("Qalereyada açmaq üçün buraya toxunun.")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        if (previewBitmap != null) {
            builder.setLargeIcon(previewBitmap)
            builder.setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(previewBitmap)
                    .bigLargeIcon(null as android.graphics.Bitmap?)
            )
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(
                (System.currentTimeMillis() and 0x7FFFFFFF).toInt(),
                builder.build()
            )
        }
    }
}
