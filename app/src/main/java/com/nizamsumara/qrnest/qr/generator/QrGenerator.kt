package com.nizamsumara.qrnest.qr.generator

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

internal object QrGenerator {
    fun encode(
        payload: String,
        correction: ErrorCorrectionLevel = ErrorCorrectionLevel.M,
        version: Int? = null,
    ): BitMatrix = QRCodeWriter().encode(
        payload,
        BarcodeFormat.QR_CODE,
        0,
        0,
        buildMap {
            put(EncodeHintType.CHARACTER_SET, Charsets.UTF_8.name())
            put(EncodeHintType.ERROR_CORRECTION, correction)
            put(EncodeHintType.MARGIN, 4)
            if (version != null) put(EncodeHintType.QR_VERSION, version)
        },
    )

    fun render(matrix: BitMatrix, size: Int): Bitmap {
        val scale = (size / matrix.width).coerceAtLeast(1)
        val side = matrix.width * scale
        val pixels = IntArray(side * side) { index ->
            if (matrix[(index % side) / scale, (index / side) / scale]) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
    }
}
