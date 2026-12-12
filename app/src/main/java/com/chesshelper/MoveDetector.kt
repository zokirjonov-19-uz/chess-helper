package com.chesshelper

import android.graphics.Bitmap
import kotlin.math.abs

class MoveDetector(
    private val onBoardSettled: (Bitmap) -> Unit
) {
    private var lastFrameSmall: Bitmap? = null
    private var isMoving = false

    fun processFrame(boardBitmap: Bitmap) {
        val small = Bitmap.createScaledBitmap(boardBitmap, 64, 64, false)
        val previous = lastFrameSmall
        if (previous == null) {
            lastFrameSmall = small
            return
        }

        val diffScore = calculateDiff(previous, small)
        previous.recycle()
        lastFrameSmall = small

        if (diffScore > 12.0) {
            isMoving = true
        } else if (isMoving && diffScore < 3.0) {
            isMoving = false
            onBoardSettled(boardBitmap)
        }
    }

    private fun calculateDiff(b1: Bitmap, b2: Bitmap): Double {
        var totalDiff = 0L
        val pixels1 = IntArray(64 * 64)
        val pixels2 = IntArray(64 * 64)
        b1.getPixels(pixels1, 0, 64, 0, 0, 64, 64)
        b2.getPixels(pixels2, 0, 64, 0, 0, 64, 64)

        for (i in pixels1.indices) {
            val r1 = (pixels1[i] shr 16) and 0xFF
            val g1 = (pixels1[i] shr 8) and 0xFF
            val bl1 = pixels1[i] and 0xFF

            val r2 = (pixels2[i] shr 16) and 0xFF
            val g2 = (pixels2[i] shr 8) and 0xFF
            val bl2 = pixels2[i] and 0xFF

            totalDiff += abs(r1 - r2) + abs(g1 - g2) + abs(bl1 - bl2)
        }
        return totalDiff.toDouble() / (64 * 64)
    }
}
