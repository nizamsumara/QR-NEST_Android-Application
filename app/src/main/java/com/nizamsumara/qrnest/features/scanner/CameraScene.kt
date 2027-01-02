package com.nizamsumara.qrnest.features.scanner

import kotlin.math.sqrt

/** Small luminance grid used only in memory to distinguish removal from a decode miss. */
internal class CameraScene private constructor(private val cells: IntArray) {
    fun resembles(other: CameraScene): Boolean {
        // Allow a one-cell shift for hand movement. Correlation ignores a uniform
        // change in brightness, such as autoexposure after restarting CameraX.
        return (-1..1).any { dy -> (-1..1).any { dx -> correlation(other, dx, dy) >= 0.72 } }
    }

    private fun correlation(other: CameraScene, dx: Int, dy: Int): Double {
        var sumA = 0
        var sumB = 0
        var squaresA = 0
        var squaresB = 0
        var product = 0
        val count = (GRID - 2) * (GRID - 2)
        for (y in 1 until GRID - 1) for (x in 1 until GRID - 1) {
            val a = cells[y * GRID + x]
            val b = other.cells[(y + dy) * GRID + x + dx]
            sumA += a
            sumB += b
            squaresA += a * a
            squaresB += b * b
            product += a * b
        }
        val varianceA = count.toDouble() * squaresA - sumA.toDouble() * sumA
        val varianceB = count.toDouble() * squaresB - sumB.toDouble() * sumB
        val minimumContrast = count.toDouble() * count * 16
        if (varianceA <= minimumContrast || varianceB <= minimumContrast) {
            return if (varianceA <= minimumContrast && varianceB <= minimumContrast) 1.0 else 0.0
        }
        return (count.toDouble() * product - sumA.toDouble() * sumB) / sqrt(varianceA * varianceB)
    }

    companion object {
        private const val GRID = 16
        private const val SAMPLES_PER_CELL = 4

        fun fromLuminance(y: ByteArray, width: Int, height: Int): CameraScene {
            val steps = GRID * SAMPLES_PER_CELL
            val sampleWidth = width - width / 4
            val sampleHeight = height - height / 4
            val left = (width - sampleWidth) / 2
            val top = (height - sampleHeight) / 2
            val cells = IntArray(GRID * GRID)
            for (row in 0 until steps) for (column in 0 until steps) {
                val sy = top + row * sampleHeight / steps
                val sx = left + column * sampleWidth / steps
                val cell = row / SAMPLES_PER_CELL * GRID + column / SAMPLES_PER_CELL
                cells[cell] += y[sy * width + sx].toInt() and 0xff
            }
            for (i in cells.indices) cells[i] /= SAMPLES_PER_CELL * SAMPLES_PER_CELL
            return CameraScene(cells)
        }
    }
}
