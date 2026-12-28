package com.nizamsumara.qrnest.qr.customization

import android.graphics.Bitmap

internal enum class QrPattern {
    CLASSIC, ROUNDED, DOTS, DIAMOND, SOFT_SQUARE, HEXAGON, PLUS, HORIZONTAL_PILL, VERTICAL_PILL,
}
internal enum class GradientDirection { HORIZONTAL, VERTICAL, DOWN_DIAGONAL, UP_DIAGONAL }
internal enum class LogoBacking { NONE, CIRCLE, ROUNDED_SQUARE }
internal const val MIN_LOGO_PERCENT = 12f
internal const val MAX_LOGO_PERCENT = 24f

internal data class QrGradient(
    val enabled: Boolean = false,
    val start: Int = 0xFF101827.toInt(),
    val end: Int = 0xFF495B73.toInt(),
    val direction: GradientDirection = GradientDirection.HORIZONTAL,
    val opacity: Int = 100,
)

internal data class QrDesign(
    val pattern: QrPattern = QrPattern.CLASSIC,
    val foreground: Int = 0xFF000000.toInt(),
    val background: Int = 0xFFFFFFFF.toInt(),
    val foregroundOpacity: Int = 100,
    val backgroundOpacity: Int = 100,
    val gradient: QrGradient = QrGradient(),
    val logo: Bitmap? = null,
    val logoSample: Int? = null,
    val logoPercent: Float = 18f,
    val logoBacking: LogoBacking = LogoBacking.NONE,
)

internal data class RenderedQr(val bitmap: Bitmap, val readable: Boolean)

internal class QrDesignSession(initialDesign: QrDesign = QrDesign()) {
    private val undoStack = ArrayDeque<QrDesign>()
    private val redoStack = ArrayDeque<QrDesign>()
    var design = initialDesign
        private set
    var rendered: RenderedQr? = null
    var panX = 0f
    var panY = 0f
    val canUndo get() = undoStack.isNotEmpty()
    val canRedo get() = redoStack.isNotEmpty()

    fun apply(next: QrDesign) {
        if (next == design) return
        record(design)
        replace(next)
    }

    fun previewChange(next: QrDesign) {
        if (next != design) replace(next)
    }

    fun finishChange(before: QrDesign) {
        if (before != design) record(before)
    }

    private fun record(previous: QrDesign) {
        if (undoStack.size == 30) undoStack.removeFirst()
        undoStack.addLast(previous)
        redoStack.clear()
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(design)
        replace(previous)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(design)
        replace(next)
    }

    fun recenter() {
        panX = 0f
        panY = 0f
    }

    fun reset() {
        recenter()
        apply(QrDesign())
    }

    private fun replace(next: QrDesign) {
        design = next
        rendered = null
    }
}
