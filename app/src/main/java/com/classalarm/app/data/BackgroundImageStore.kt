package com.classalarm.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object BackgroundImageStore {

    private const val BG_FILE_NAME = "schedule_bg.jpg"

    suspend fun saveFromUri(context: Context, uri: Uri): Result<String> {
        val destFile = File(context.applicationContext.filesDir, BG_FILE_NAME)
        return ImageDecodeHelper.cacheUriToJpegFile(
            context = context,
            uri = uri,
            destFile = destFile,
            maxDim = 1800,
            quality = 90
        ).map { it.absolutePath }
    }

    fun clear(context: Context) {
        val destFile = File(context.applicationContext.filesDir, BG_FILE_NAME)
        if (destFile.exists()) destFile.delete()
    }

    suspend fun loadBitmap(path: String): Bitmap? = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext null
        val file = File(path)
        if (!file.exists()) return@withContext null
        runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }
}
