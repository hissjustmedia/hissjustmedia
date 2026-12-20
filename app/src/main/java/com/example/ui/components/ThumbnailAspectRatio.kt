package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.util.LruCache
import kotlin.math.abs

object ThumbnailAspectRatioCache {
    private val cache = LruCache<String, Float>(400)

    fun get(key: String): Float? = cache.get(key)

    fun put(key: String, ratio: Float) {
        if (key.isNotBlank() && ratio.isFinite() && ratio > 0f) {
            cache.put(key, ratio)
        }
    }

    /**
     * Detects active video aspect ratio from a thumbnail bitmap, trimming YouTube's
     * black letterbox bars (e.g. 4:3 hqdefault wrapping 16:9) and symmetric uniform
     * pillarbox bars (e.g. 16:9 maxres wrapping 1:1 album art or 9:16 video).
     */
    fun detectFromBitmap(bitmap: Bitmap, isTopicHint: Boolean = false): Float {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return if (isTopicHint) 1f else 16f / 9f

        if (isTopicHint) return 1f

        val rawRatio = w.toFloat() / h.toFloat()
        if (abs(rawRatio - 1f) <= 0.06f) return 1f

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
            return snapStandardRatio(rawRatio)
        }

        // 1. Detect symmetric black horizontal letterbox bars (top & bottom)
        var topTrim = 0
        var bottomTrim = 0
        if (rawRatio < 1.65f) {
            val maxScanY = (h * 0.25f).toInt().coerceAtLeast(1)
            val xSamples = 18
            val xStart = (w * 0.15f).toInt()
            val xEnd = (w * 0.85f).toInt().coerceAtLeast(xStart + 1)

            while (topTrim < maxScanY && isDarkUniformRow(bitmap, topTrim, xStart, xEnd, xSamples)) {
                topTrim++
            }
            while (bottomTrim < maxScanY && isDarkUniformRow(bitmap, h - 1 - bottomTrim, xStart, xEnd, xSamples)) {
                bottomTrim++
            }
            if (topTrim < (h * 0.04f).toInt() || bottomTrim < (h * 0.04f).toInt() ||
                abs(topTrim - bottomTrim) > (h * 0.08f).toInt()
            ) {
                topTrim = 0
                bottomTrim = 0
            }
        }

        val activeTop = topTrim
        val activeBottom = (h - 1 - bottomTrim).coerceAtLeast(activeTop + 1)
        val activeH = activeBottom - activeTop + 1

        // 2. Detect symmetric vertical pillarbox bars (left & right)
        var leftBar = 0
        var rightBar = 0
        if (w > activeH) {
            val maxScanX = (w * 0.36f).toInt().coerceAtLeast(1)
            val yStart = activeTop + (activeH * 0.08f).toInt()
            val yEnd = (activeBottom - (activeH * 0.08f).toInt()).coerceAtLeast(yStart + 1)
            val ySamples = 18

            val leftRef = columnStats(bitmap, 0, yStart, yEnd, ySamples)
            val rightRef = columnStats(bitmap, w - 1, yStart, yEnd, ySamples)

            if (leftRef.isUniformBar && rightRef.isUniformBar) {
                while (leftBar < maxScanX) {
                    val col = columnStats(bitmap, leftBar, yStart, yEnd, ySamples)
                    if (!col.matchesBar(leftRef)) break
                    leftBar++
                }
                while (rightBar < maxScanX) {
                    val col = columnStats(bitmap, w - 1 - rightBar, yStart, yEnd, ySamples)
                    if (!col.matchesBar(rightRef)) break
                    rightBar++
                }

                val minBar = (w * 0.06f).toInt()
                val symTolerance = (w * 0.08f).toInt().coerceAtLeast(4)
                if (leftBar < minBar || rightBar < minBar || abs(leftBar - rightBar) > symTolerance) {
                    leftBar = 0
                    rightBar = 0
                }
            }
        }

        val activeW = (w - leftBar - rightBar).coerceAtLeast(1)
        if (activeW < (w * 0.25f).toInt()) {
            return snapStandardRatio(rawRatio)
        }

        return snapStandardRatio(activeW.toFloat() / activeH.toFloat())
    }

    private fun snapStandardRatio(ratio: Float): Float {
        return when {
            ratio in 0.94f..1.06f -> 1f
            ratio in 0.52f..0.60f -> 9f / 16f
            ratio in 0.76f..0.84f -> 0.8f
            ratio in 1.28f..1.38f -> 4f / 3f
            ratio in 1.70f..1.85f -> 16f / 9f
            else -> ratio.coerceIn(0.5f, 2.4f)
        }
    }

    private fun isDarkUniformRow(
        bitmap: Bitmap,
        y: Int,
        xStart: Int,
        xEnd: Int,
        samples: Int
    ): Boolean {
        val step = ((xEnd - xStart) / samples).coerceAtLeast(1)
        var maxChannel = 0
        var x = xStart
        while (x <= xEnd) {
            val px = bitmap.getPixel(x, y)
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            val m = maxOf(r, g, b)
            if (m > maxChannel) maxChannel = m
            if (maxChannel > 24) return false
            x += step
        }
        return true
    }

    private data class ColumnStats(
        val avgR: Int,
        val avgG: Int,
        val avgB: Int,
        val maxSpread: Int,
        val isDark: Boolean
    ) {
        val isUniformBar: Boolean
            get() = isDark || maxSpread <= 18

        fun matchesBar(ref: ColumnStats): Boolean {
            if (ref.isDark && isDark) return true
            if (!isUniformBar) return false
            val diff = maxOf(abs(avgR - ref.avgR), abs(avgG - ref.avgG), abs(avgB - ref.avgB))
            return diff <= 26
        }
    }

    private fun columnStats(
        bitmap: Bitmap,
        x: Int,
        yStart: Int,
        yEnd: Int,
        samples: Int
    ): ColumnStats {
        val step = ((yEnd - yStart) / samples).coerceAtLeast(1)
        var minR = 255
        var maxR = 0
        var minG = 255
        var maxG = 0
        var minB = 255
        var maxB = 0
        var sumR = 0
        var sumG = 0
        var sumB = 0
        var count = 0

        var y = yStart
        while (y <= yEnd) {
            val px = bitmap.getPixel(x, y)
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            if (r < minR) minR = r
            if (r > maxR) maxR = r
            if (g < minG) minG = g
            if (g > maxG) maxG = g
            if (b < minB) minB = b
            if (b > maxB) maxB = b
            sumR += r
            sumG += g
            sumB += b
            count++
            y += step
        }

        val safeCount = count.coerceAtLeast(1)
        val spread = maxOf(maxR - minR, maxG - minG, maxB - minB)
        val isDark = maxOf(maxR, maxG, maxB) <= 24
        return ColumnStats(
            avgR = sumR / safeCount,
            avgG = sumG / safeCount,
            avgB = sumB / safeCount,
            maxSpread = spread,
            isDark = isDark
        )
    }
}
