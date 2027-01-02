package com.nizamsumara.qrnest.qr.scanner

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.ResultPointCallback
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.IOException

internal object QrScanDecoder {
    private const val MAX_IMAGE_EDGE = 2560
    private const val MAX_IMAGE_PIXELS = 5_000_000L
    private val hints = mapOf(DecodeHintType.TRY_HARDER to true)

    sealed interface GalleryResult {
        data class Found(val content: String) : GalleryResult
        data object NoQr : GalleryResult
        data object Unreadable : GalleryResult
    }

    sealed interface CameraFrame {
        data class Decoded(val content: String) : CameraFrame
        data object Unreadable : CameraFrame
        data object NoQr : CameraFrame
    }

    fun decodeCamera(y: ByteArray, width: Int, height: Int): CameraFrame {
        val source = PlanarYUVLuminanceSource(y, width, height, 0, 0, width, height, false)
        val normal = readCamera(source)
        if (normal is CameraFrame.Decoded) return normal
        val inverted = readCamera(source.invert())
        return if (inverted is CameraFrame.Decoded || normal == CameraFrame.NoQr) inverted else normal
    }

    private fun readCamera(source: LuminanceSource): CameraFrame {
        var points = 0
        val cameraHints = hints + (DecodeHintType.NEED_RESULT_POINT_CALLBACK to ResultPointCallback { points++ })
        return try {
            CameraFrame.Decoded(QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), cameraHints).text)
        } catch (_: NotFoundException) {
            if (points >= 2) CameraFrame.Unreadable else CameraFrame.NoQr
        } catch (_: ReaderException) {
            // ZXing found a symbol but its format or checksum could not be read.
            CameraFrame.Unreadable
        }
    }

    fun decodeImage(resolver: ContentResolver, uri: Uri): GalleryResult = try {
        val dimensions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, dimensions) }
        val sample = sampleSize(dimensions.outWidth, dimensions.outHeight)
        if (sample == null) {
            GalleryResult.Unreadable
        } else {
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            if (bitmap == null) {
                GalleryResult.Unreadable
            } else {
                try {
                    val width = bitmap.width
                    val height = bitmap.height
                    if (width.toLong() * height > MAX_IMAGE_PIXELS) {
                        GalleryResult.Unreadable
                    } else {
                        val pixels = IntArray(width * height)
                        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                        decode(RGBLuminanceSource(width, height, pixels))
                            ?.let(GalleryResult::Found) ?: GalleryResult.NoQr
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        }
    } catch (_: IOException) {
        GalleryResult.Unreadable
    } catch (_: SecurityException) {
        GalleryResult.Unreadable
    } catch (_: IllegalArgumentException) {
        GalleryResult.Unreadable
    }

    internal fun sampleSize(width: Int, height: Int): Int? {
        if (width <= 0 || height <= 0) return null
        var sample = 1
        while (maxOf(width, height).toLong() > MAX_IMAGE_EDGE.toLong() * sample ||
            (width.toLong() + sample - 1) / sample * ((height.toLong() + sample - 1) / sample) > MAX_IMAGE_PIXELS
        ) {
            sample *= 2
        }
        return sample
    }

    private fun decode(source: LuminanceSource): String? = read(source) ?: read(source.invert())

    private fun read(source: LuminanceSource): String? = try {
        QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), hints).text
    } catch (_: ReaderException) {
        null
    }
}
