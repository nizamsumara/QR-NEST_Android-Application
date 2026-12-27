package com.nizamsumara.qrnest.features.generate.preview

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider


import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.TimeUnit

class QrShareProvider : FileProvider()

internal object QrImageFiles {
    const val MIME_TYPE = "image/png"
    private const val SHARE_DIRECTORY = "qr-shares"
    const val IMAGE_SIZE = 1024

    fun fileName(): String = "QR-Nest-${System.currentTimeMillis()}.png"

    @RequiresApi(Build.VERSION_CODES.Q)
    fun saveToGallery(context: Context, bitmap: () -> Bitmap) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName())
            put(MediaStore.Images.Media.MIME_TYPE, MIME_TYPE)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/QR Nest")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Could not create gallery entry")
        var published = false
        try {
            writeToUri(context, uri, bitmap)
            val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            if (resolver.update(uri, ready, null, null) < 1) throw IOException("Could not publish gallery entry")
            published = true
        } finally {
            if (!published) runCatching { resolver.delete(uri, null, null) }
        }
    }

    fun writeToDocument(context: Context, uri: Uri, bitmap: () -> Bitmap) {
        try {
            writeToUri(context, uri, bitmap)
        } catch (failure: Exception) {
            runCatching { context.contentResolver.delete(uri, null, null) }
            throw failure
        }
    }

    fun createShare(context: Context, bitmap: () -> Bitmap): Uri {
        val directory = File(context.cacheDir, SHARE_DIRECTORY)
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Could not create image cache")
        val image = File.createTempFile("QR-Nest-", ".png", directory)
        var completed = false
        try {
            image.outputStream().use { writePng(bitmap, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.qr-share", image)
            completed = true
            return uri
        } finally {
            if (!completed) image.delete()
        }
    }

    fun deleteExpiredShares(context: Context) {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        File(context.cacheDir, SHARE_DIRECTORY).listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) file.delete()
        }
    }

    private fun writeToUri(context: Context, uri: Uri, bitmap: () -> Bitmap) {
        val stream = context.contentResolver.openOutputStream(uri, "w")
            ?: throw IOException("Could not open image output")
        stream.use { writePng(bitmap, it) }
    }

    private fun writePng(bitmap: () -> Bitmap, output: OutputStream) {
        if (!bitmap().compress(Bitmap.CompressFormat.PNG, 100, output)) throw IOException("Could not encode PNG")
    }
}
