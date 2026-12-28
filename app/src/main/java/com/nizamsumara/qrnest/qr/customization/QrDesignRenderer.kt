package com.nizamsumara.qrnest.qr.customization

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.WriterException
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.nizamsumara.qrnest.qr.generator.QrGenerator
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.decoder.Version

internal object QrDesignRenderer {
    private const val QUIET_ZONE = 4
    private const val OUTPUT_SIZE = 1024
    private const val MIN_LOGO_QR_VERSION = 4

    fun render(baseMatrix: BitMatrix, payload: String, design: QrDesign): RenderedQr {
        val logo = design.logo ?: return renderMatrix(baseMatrix, payload, design)
        val competingLogo = design.logoSample == null && containsCompetingCode(logo, payload)
        val correction = ErrorCorrectionLevel.H
        val corrected = try {
            val matrix = QrGenerator.encode(payload, correction)
            if (versionOf(matrix) < MIN_LOGO_QR_VERSION) {
                QrGenerator.encode(payload, correction, version = MIN_LOGO_QR_VERSION)
            } else {
                matrix
            }
        } catch (_: WriterException) {
            return renderMatrix(baseMatrix, payload, design, competingLogo)
        }
        val first = renderMatrix(corrected, payload, design, competingLogo)
        if (first.readable || competingLogo) return first

        // A larger symbol changes the module spacing beneath the logo. Keep the requested
        // zoom and accept only a complete rendered image whose decoded contents match exactly.
        val version = versionOf(corrected)
        for (candidateVersion in (version + 1)..minOf(version + 2, 40)) {
            val matrix = QrGenerator.encode(payload, correction, version = candidateVersion)
            val candidate = renderMatrix(matrix, payload, design)
            if (candidate.readable) {
                first.bitmap.recycle()
                return candidate
            }
            candidate.bitmap.recycle()
        }
        return first
    }

    private fun versionOf(matrix: BitMatrix): Int =
        Version.getProvisionalVersionForDimension(matrix.width - QUIET_ZONE * 2).versionNumber

    private fun renderMatrix(
        matrix: BitMatrix, payload: String, design: QrDesign, competingLogo: Boolean = false,
    ): RenderedQr {
        val step = OUTPUT_SIZE / matrix.width
        val size = matrix.width * step
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val background = Paint().apply {
            color = design.background
            alpha = 255 * design.backgroundOpacity / 100
        }
        canvas.drawColor(Color.WHITE)
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), background)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = design.foreground
            alpha = 255 * design.foregroundOpacity / 100
            if (design.gradient.enabled) {
                shader = gradient(design.gradient, size.toFloat())
                alpha = 255 * design.gradient.opacity / 100
            }
        }

        val symbol = matrix.width - QUIET_ZONE * 2
        val protected = functionModules(symbol)
        val modulePath = Path()
        val roundFinders = design.pattern == QrPattern.ROUNDED
        val finderEnd = symbol - 7
        for (y in 0 until symbol) {
            for (x in 0 until symbol) {
                if (!matrix[x + QUIET_ZONE, y + QUIET_ZONE]) continue
                if (roundFinders && ((x < 7 && y < 7) || (x >= finderEnd && y < 7) ||
                        (x < 7 && y >= finderEnd))
                ) continue
                val left = ((x + QUIET_ZONE) * step).toFloat()
                val top = ((y + QUIET_ZONE) * step).toFloat()
                val pattern = if (protected[x, y]) QrPattern.CLASSIC else design.pattern
                drawModule(canvas, pattern, left, top, step.toFloat(), paint, modulePath)
            }
        }
        if (roundFinders) {
            for ((x, y) in listOf(0 to 0, finderEnd to 0, 0 to finderEnd)) {
                drawRoundedFinder(canvas, (x + QUIET_ZONE) * step, (y + QUIET_ZONE) * step, step, paint)
            }
        }
        design.logo?.let { drawLogo(canvas, it, design, size / 2f, symbol * step * design.logoPercent.coerceIn(MIN_LOGO_PERCENT, MAX_LOGO_PERCENT) / 100f) }
        return RenderedQr(bitmap, !competingLogo && decodesTo(bitmap, payload))
    }

    internal fun drawModule(
        canvas: Canvas, pattern: QrPattern, left: Float, top: Float, step: Float, paint: Paint, path: Path,
    ) {
        val right = left + step
        val bottom = top + step
        val cx = left + step / 2f
        val cy = top + step / 2f
        when (pattern) {
            QrPattern.CLASSIC -> canvas.drawRect(left, top, right, bottom, paint)
            QrPattern.ROUNDED -> {
                val gap = step * .14f
                canvas.drawRect(left + gap, top + gap, right - gap, bottom - gap, paint)
            }
            QrPattern.DOTS -> canvas.drawCircle(cx, cy, step * .46f, paint)
            QrPattern.DIAMOND -> {
                path.rewind()
                path.moveTo(cx, top)
                path.lineTo(right, cy)
                path.lineTo(cx, bottom)
                path.lineTo(left, cy)
                path.close()
                canvas.drawPath(path, paint)
            }
            QrPattern.SOFT_SQUARE -> canvas.drawRoundRect(left, top, right, bottom, step * .18f, step * .18f, paint)
            QrPattern.HEXAGON -> {
                val edge = step * .25f
                val inset = step * .05f
                path.rewind()
                path.moveTo(left + edge, top + inset)
                path.lineTo(right - edge, top + inset)
                path.lineTo(right, cy)
                path.lineTo(right - edge, bottom - inset)
                path.lineTo(left + edge, bottom - inset)
                path.lineTo(left, cy)
                path.close()
                canvas.drawPath(path, paint)
            }
            QrPattern.PLUS -> {
                val inset = step * .21f
                // One path avoids drawing the overlapping center twice at reduced opacity.
                path.rewind()
                path.addRect(left + inset, top, right - inset, bottom, Path.Direction.CW)
                path.addRect(left, top + inset, right, bottom - inset, Path.Direction.CW)
                canvas.drawPath(path, paint)
            }
            QrPattern.HORIZONTAL_PILL -> {
                val inset = step * .18f
                canvas.drawRoundRect(left, top + inset, right, bottom - inset, step / 2, step / 2, paint)
            }
            QrPattern.VERTICAL_PILL -> {
                val inset = step * .18f
                canvas.drawRoundRect(left + inset, top, right - inset, bottom, step / 2, step / 2, paint)
            }
        }
    }

    internal fun decodesTo(bitmap: Bitmap, payload: String): Boolean {
        val side = bitmap.width
        val pixels = IntArray(side * bitmap.height)
        bitmap.getPixels(pixels, 0, side, 0, 0, side, bitmap.height)
        val image = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, bitmap.height, pixels)))
        return try {
            QRCodeReader().decode(image).text == payload
        } catch (_: ReaderException) {
            false
        }
    }

    private fun containsCompetingCode(logo: Bitmap, payload: String): Boolean {
        // Inspect the same square crop used in the design, at a scale where a small
        // embedded symbol can be detected independently of the larger output QR.
        val crop = createBitmap(LOGO_PIXELS, LOGO_PIXELS)
        val canvas = Canvas(crop)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(logo, logoCrop(logo), Rect(0, 0, LOGO_PIXELS, LOGO_PIXELS),
            Paint(Paint.FILTER_BITMAP_FLAG))
        val pixels = IntArray(LOGO_PIXELS * LOGO_PIXELS)
        crop.getPixels(pixels, 0, LOGO_PIXELS, 0, 0, LOGO_PIXELS, LOGO_PIXELS)
        crop.recycle()
        val source = RGBLuminanceSource(LOGO_PIXELS, LOGO_PIXELS, pixels)
        val hints = mapOf(DecodeHintType.TRY_HARDER to true)
        return listOf(source, source.invert()).any { luminance ->
            val image = BinaryBitmap(HybridBinarizer(luminance))
            val single = try {
                QRCodeReader().decode(image, hints).text
            } catch (_: ReaderException) {
                null
            }
            (single != null && single != payload) || try {
                QRCodeMultiReader().decodeMultiple(image, hints).any { it.text != payload }
            } catch (_: ReaderException) {
                false
            }
        }
    }

    private fun drawRoundedFinder(canvas: Canvas, x: Int, y: Int, step: Int, paint: Paint) {
        val finder = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRoundRect(x.toFloat(), y.toFloat(), (x + 7 * step).toFloat(), (y + 7 * step).toFloat(),
                .8f * step, .8f * step, Path.Direction.CW)
            addRoundRect((x + step).toFloat(), (y + step).toFloat(), (x + 6 * step).toFloat(),
                (y + 6 * step).toFloat(), .45f * step, .45f * step, Path.Direction.CW)
        }
        canvas.drawPath(finder, paint)
        canvas.drawRoundRect((x + 2 * step).toFloat(), (y + 2 * step).toFloat(), (x + 5 * step).toFloat(),
            (y + 5 * step).toFloat(), .65f * step, .65f * step, paint)
    }

    private fun functionModules(symbol: Int): BitMatrix {
        val version = Version.getProvisionalVersionForDimension(symbol)
        val mask = BitMatrix(symbol)
        mask.setRegion(0, 0, 9, 9)
        mask.setRegion(symbol - 8, 0, 8, 9)
        mask.setRegion(0, symbol - 8, 9, 8)
        mask.setRegion(6, 9, 1, symbol - 17)
        mask.setRegion(9, 6, symbol - 17, 1)
        val centers = version.alignmentPatternCenters
        for ((row, y) in centers.withIndex()) {
            for ((column, x) in centers.withIndex()) {
                val overlapsFinder = (row == 0 && (column == 0 || column == centers.lastIndex)) ||
                    (row == centers.lastIndex && column == 0)
                if (!overlapsFinder) mask.setRegion(x - 2, y - 2, 5, 5)
            }
        }
        if (version.versionNumber >= 7) {
            mask.setRegion(symbol - 11, 0, 3, 6)
            mask.setRegion(0, symbol - 11, 6, 3)
        }
        return mask
    }

    private fun gradient(settings: QrGradient, side: Float): Shader {
        val points = when (settings.direction) {
            GradientDirection.HORIZONTAL -> floatArrayOf(0f, 0f, side, 0f)
            GradientDirection.VERTICAL -> floatArrayOf(0f, 0f, 0f, side)
            GradientDirection.DOWN_DIAGONAL -> floatArrayOf(0f, 0f, side, side)
            GradientDirection.UP_DIAGONAL -> floatArrayOf(0f, side, side, 0f)
        }
        return LinearGradient(points[0], points[1], points[2], points[3],
            settings.start, settings.end, Shader.TileMode.CLAMP)
    }

    private fun drawLogo(canvas: Canvas, logo: Bitmap, design: QrDesign, center: Float, width: Float) {
        val half = width / 2
        val bounds = RectF(center - half, center - half, center + half, center + half)
        val backing = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val inset = when (design.logoBacking) {
            LogoBacking.NONE -> 0f
            LogoBacking.CIRCLE -> {
                canvas.drawCircle(center, center, half, backing)
                width * .15f
            }
            LogoBacking.ROUNDED_SQUARE -> {
                canvas.drawRoundRect(bounds, width * .18f, width * .18f, backing)
                width * .08f
            }
        }
        bounds.inset(inset, inset)
        canvas.drawBitmap(logo, logoCrop(logo), bounds, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private fun logoCrop(logo: Bitmap): Rect {
        val sourceSide = minOf(logo.width, logo.height)
        val x = (logo.width - sourceSide) / 2
        val y = (logo.height - sourceSide) / 2
        return Rect(x, y, x + sourceSide, y + sourceSide)
    }
}
