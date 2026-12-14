package com.classalarm.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ImageDecodeHelper {

    /**
     * Decodes a picked image Uri safely on Android 8..16 (including vivo OriginOS 7).
     * Never opens the ContentProvider InputStream twice, and uses ImageDecoder on API 28+
     * for native HEIF/HDR/PNG/JPEG compatibility.
     */
    suspend fun decodeScaledBitmap(
        context: Context,
        uri: Uri,
        maxDim: Int
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            // Fast path for local file Uri
            if (uri.scheme == "file") {
                val path = uri.path ?: error("无效的本地图片路径")
                val raw = BitmapFactory.decodeFile(path) ?: error("本地图片解码失败")
                return@runCatching scaleDownIfNeeded(raw, maxDim)
            }

            // Primary path on API 28+: ImageDecoder handles vivo Gallery / PhotoPicker / HEIF / HDR cleanly
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val decoded = runCatching {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val w = info.size.width
                        val h = info.size.height
                        if (w > maxDim || h > maxDim) {
                            val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
                            decoder.setTargetSize(
                                (w * ratio).toInt().coerceAtLeast(1),
                                (h * ratio).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                }.getOrNull()
                if (decoded != null) {
                    return@runCatching scaleDownIfNeeded(decoded, maxDim)
                }
            }

            // Fallback: single-pass readBytes() + decodeByteArray (never opens ContentResolver twice!)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("系统相册未返回图片数据流 (uri=${uri.scheme})")
            if (bytes.isEmpty()) error("读取到的图片为空文件")

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            var sampleSize = 1
            while (boundsOpts.outWidth / sampleSize > maxDim * 2 || boundsOpts.outHeight / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: error("图片格式解码失败 (${bytes.size} bytes)")
            scaleDownIfNeeded(rawBitmap, maxDim)
        }
    }

    suspend fun cacheUriToJpegFile(
        context: Context,
        uri: Uri,
        destFile: File,
        maxDim: Int = 2200,
        quality: Int = 92
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeScaledBitmap(context, uri, maxDim).getOrThrow()
            val tmp = File(destFile.parentFile, "${destFile.name}.tmp")
            FileOutputStream(tmp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            bitmap.recycle()
            if (destFile.exists()) destFile.delete()
            if (!tmp.renameTo(destFile)) {
                tmp.copyTo(destFile, overwrite = true)
                tmp.delete()
            }
            destFile
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, newW, newH, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }
}
