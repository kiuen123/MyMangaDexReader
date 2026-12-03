package com.example.mymangadexreader.ui.reader

import android.graphics.Bitmap
import android.graphics.Color
import coil.size.Size
import coil.transform.Transformation

/**
 * Trims near-white borders around manga pages while guarding against over-cropping
 * white-background panels.
 */
class AutoCropWhiteBordersTransformation : Transformation {
    override val cacheKey: String = "auto_crop_white_borders_v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        if (w < 64 || h < 64) return input

        val stepX = (w / 120).coerceIn(1, 6)
        val stepY = (h / 120).coerceIn(1, 6)

        fun isWhitePixel(px: Int): Boolean {
            val a = Color.alpha(px)
            if (a < 20) return true
            return Color.red(px) >= 242 && Color.green(px) >= 242 && Color.blue(px) >= 242
        }

        fun isRowWhite(y: Int): Boolean {
            for (x in 0 until w step stepX) {
                if (!isWhitePixel(input.getPixel(x, y))) return false
            }
            return true
        }

        fun isColWhite(x: Int, top: Int, bottom: Int): Boolean {
            for (y in top..bottom step stepY) {
                if (!isWhitePixel(input.getPixel(x, y))) return false
            }
            return true
        }

        val maxTopCrop = (h * 0.25f).toInt()
        val maxSideCrop = (w * 0.25f).toInt()

        var top = 0
        while (top < maxTopCrop && isRowWhite(top)) top += 2

        var bottom = h - 1
        while (bottom > h - 1 - maxTopCrop && bottom > top + h * 0.4f && isRowWhite(bottom)) bottom -= 2

        var left = 0
        while (left < maxSideCrop && isColWhite(left, top, bottom)) left += 2

        var right = w - 1
        while (right > w - 1 - maxSideCrop && right > left + w * 0.4f && isColWhite(right, top, bottom)) right -= 2

        val cropLeft = (left - 4).coerceAtLeast(0)
        val cropTop = (top - 4).coerceAtLeast(0)
        val cropRight = (right + 4).coerceAtMost(w - 1)
        val cropBottom = (bottom + 4).coerceAtMost(h - 1)

        val newW = cropRight - cropLeft + 1
        val newH = cropBottom - cropTop + 1

        // Only crop if meaningful border (>= 12px on either axis) and safe dimensions remain
        if ((w - newW < 12 && h - newH < 12) || newW < (w * 0.4f).toInt() || newH < (h * 0.4f).toInt()) {
            return input
        }

        return Bitmap.createBitmap(input, cropLeft, cropTop, newW, newH)
    }
}
