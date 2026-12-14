package com.wusper.floatpet.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object CutoutProcessor {

    data class SegmentationResult(
        val mask: FloatArray, // width * height, values in 0f..1f
        val width: Int,
        val height: Int,
        val usedMlKit: Boolean,
    )

    /**
     * Runs Google ML Kit Subject Segmentation on-device to produce a high-precision
     * foreground confidence mask (0f..1f). Falls back to adaptive border-color matting
     * if Play Services ML Kit module is unavailable on the device.
     */
    suspend fun autoSegment(source: Bitmap): SegmentationResult = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val mlMask = runMlKitSubjectSegmentation(source)
        if (mlMask != null && mlMask.size == w * h) {
            SegmentationResult(mlMask, w, h, usedMlKit = true)
        } else {
            SegmentationResult(fallbackSmartBorderSegment(source), w, h, usedMlKit = false)
        }
    }

    private suspend fun runMlKitSubjectSegmentation(bitmap: Bitmap): FloatArray? =
        suspendCancellableCoroutine { cont ->
            try {
                val options = SubjectSegmenterOptions.Builder()
                    .enableForegroundConfidenceMask()
                    .build()
                val segmenter = SubjectSegmentation.getClient(options)
                val inputImage = InputImage.fromBitmap(bitmap, 0)
                segmenter.process(inputImage)
                    .addOnSuccessListener { result ->
                        val buffer = result.foregroundConfidenceMask
                        if (buffer != null) {
                            buffer.rewind()
                            val arr = FloatArray(buffer.remaining())
                            buffer.get(arr)
                            segmenter.close()
                            if (cont.isActive) cont.resume(arr)
                        } else {
                            segmenter.close()
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                    .addOnFailureListener {
                        segmenter.close()
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (_: Throwable) {
                if (cont.isActive) cont.resume(null)
            }
        }

    /**
     * Local fallback matting algorithm: samples border pixels to estimate background
     * color distribution, runs flood-fill from image edges with soft distance falloff.
     */
    private fun fallbackSmartBorderSegment(bitmap: Bitmap): FloatArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0
        for (x in 0 until w) {
            val top = pixels[x]
            val bot = pixels[(h - 1) * w + x]
            sumR += Color.red(top) + Color.red(bot)
            sumG += Color.green(top) + Color.green(bot)
            sumB += Color.blue(top) + Color.blue(bot)
            count += 2
        }
        for (y in 0 until h) {
            val left = pixels[y * w]
            val right = pixels[y * w + (w - 1)]
            sumR += Color.red(left) + Color.red(right)
            sumG += Color.green(left) + Color.green(right)
            sumB += Color.blue(left) + Color.blue(right)
            count += 2
        }
        val bgR = (sumR / max(1, count)).toFloat()
        val bgG = (sumG / max(1, count)).toFloat()
        val bgB = (sumB / max(1, count)).toFloat()

        val mask = FloatArray(w * h) { 1f }
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun colorDist(pixel: Int): Float {
            val dr = Color.red(pixel) - bgR
            val dg = Color.green(pixel) - bgG
            val db = Color.blue(pixel) - bgB
            return sqrt(dr * dr + dg * dg + db * db)
        }

        val threshold = 58f
        fun enqueueIfBg(idx: Int) {
            if (visited[idx]) return
            val dist = colorDist(pixels[idx])
            if (dist < threshold) {
                visited[idx] = true
                mask[idx] = ((dist - 22f) / (threshold - 22f)).coerceIn(0f, 1f)
                queue[tail++] = idx
            }
        }

        for (x in 0 until w) {
            enqueueIfBg(x)
            enqueueIfBg((h - 1) * w + x)
        }
        for (y in 0 until h) {
            enqueueIfBg(y * w)
            enqueueIfBg(y * w + (w - 1))
        }

        while (head < tail) {
            val idx = queue[head++]
            val x = idx % w
            val y = idx / w
            if (x > 0) enqueueIfBg(idx - 1)
            if (x < w - 1) enqueueIfBg(idx + 1)
            if (y > 0) enqueueIfBg(idx - w)
            if (y < h - 1) enqueueIfBg(idx + w)
        }
        return mask
    }

    /**
     * Paints a circular brush stroke onto the float mask (0f..1f) with configurable
     * radius and hardness (0f = soft gradient, 1f = crisp edge).
     */
    fun applyBrushStroke(
        mask: FloatArray,
        width: Int,
        height: Int,
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        radiusPx: Float,
        hardness: Float,
        erase: Boolean,
    ) {
        val dist = hypot((toX - fromX).toDouble(), (toY - fromY).toDouble()).toFloat()
        val step = max(1f, radiusPx * 0.25f)
        val steps = max(1, (dist / step).toInt())
        val targetVal = if (erase) 0f else 1f
        val innerR = radiusPx * hardness.coerceIn(0f, 0.99f)

        for (s in 0..steps) {
            val t = if (steps == 0) 0f else s.toFloat() / steps.toFloat()
            val cx = fromX + (toX - fromX) * t
            val cy = fromY + (toY - fromY) * t

            val minX = max(0, (cx - radiusPx).toInt())
            val maxX = min(width - 1, (cx + radiusPx).toInt())
            val minY = max(0, (cy - radiusPx).toInt())
            val maxY = min(height - 1, (cy + radiusPx).toInt())

            for (y in minY..maxY) {
                val dy = y - cy
                val rowOff = y * width
                for (x in minX..maxX) {
                    val dx = x - cx
                    val d = sqrt(dx * dx + dy * dy)
                    if (d <= radiusPx) {
                        val strength = if (d <= innerR) {
                            1f
                        } else {
                            (1f - (d - innerR) / max(0.001f, radiusPx - innerR)).coerceIn(0f, 1f)
                        }
                        val idx = rowOff + x
                        val cur = mask[idx]
                        mask[idx] = if (erase) {
                            min(cur, cur * (1f - strength))
                        } else {
                            max(cur, cur + (targetVal - cur) * strength)
                        }
                    }
                }
            }
        }
    }

    /**
     * Applies edge threshold/choke and separable box-blur feathering to the float mask,
     * then composites the final ARGB_8888 bitmap.
     */
    fun composeOutput(
        source: Bitmap,
        rawMask: FloatArray,
        featherRadius: Int,
        edgeThreshold: Float, // 0.05f..0.95f, default 0.5f
        showRedOverlay: Boolean = false,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val size = w * h
        val adjusted = FloatArray(size)

        // Contrast/threshold shaping around edgeThreshold
        val low = (edgeThreshold - 0.12f).coerceIn(0f, 0.95f)
        val high = (edgeThreshold + 0.12f).coerceIn(low + 0.02f, 1f)
        val span = high - low
        for (i in 0 until size) {
            val v = rawMask[i]
            adjusted[i] = ((v - low) / span).coerceIn(0f, 1f)
        }

        val finalMask = if (featherRadius > 0) {
            separableBlur(adjusted, w, h, featherRadius.coerceIn(1, 30))
        } else {
            adjusted
        }

        val srcPixels = IntArray(size)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        val outPixels = IntArray(size)

        if (showRedOverlay) {
            for (i in 0 until size) {
                val p = srcPixels[i]
                val a = finalMask[i]
                val inv = (1f - a) * 0.55f
                val r = (Color.red(p) * (1f - inv) + 235f * inv).toInt().coerceIn(0, 255)
                val g = (Color.green(p) * (1f - inv) + 40f * inv).toInt().coerceIn(0, 255)
                val b = (Color.blue(p) * (1f - inv) + 40f * inv).toInt().coerceIn(0, 255)
                outPixels[i] = Color.argb(255, r, g, b)
            }
        } else {
            for (i in 0 until size) {
                val p = srcPixels[i]
                val origA = Color.alpha(p) / 255f
                val alpha = (finalMask[i] * origA * 255f).toInt().coerceIn(0, 255)
                outPixels[i] = (alpha shl 24) or (p and 0x00FFFFFF)
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun separableBlur(input: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val temp = FloatArray(w * h)
        val out = FloatArray(w * h)
        val diam = radius * 2 + 1

        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (i in -radius..radius) {
                sum += input[row + i.coerceIn(0, w - 1)]
            }
            for (x in 0 until w) {
                temp[row + x] = sum / diam
                val removeIdx = (x - radius).coerceIn(0, w - 1)
                val addIdx = (x + radius + 1).coerceIn(0, w - 1)
                sum += input[row + addIdx] - input[row + removeIdx]
            }
        }

        // Vertical pass
        for (x in 0 until w) {
            var sum = 0f
            for (i in -radius..radius) {
                sum += temp[i.coerceIn(0, h - 1) * w + x]
            }
            for (y in 0 until h) {
                out[y * w + x] = sum / diam
                val removeY = (y - radius).coerceIn(0, h - 1)
                val addY = (y + radius + 1).coerceIn(0, h - 1)
                sum += temp[addY * w + x] - temp[removeY * w + x]
            }
        }

        return out
    }

    /**
     * Composites the final cutout onto a full native-resolution bitmap by bilinearly
     * upscaling the edited confidence mask and scaling the feather radius proportionally.
     */
    fun composeOutputAtResolution(
        original: Bitmap,
        rawMask: FloatArray,
        maskWidth: Int,
        maskHeight: Int,
        featherRadius: Int,
        edgeThreshold: Float,
    ): Bitmap {
        val dstW = original.width
        val dstH = original.height
        if (dstW == maskWidth && dstH == maskHeight && rawMask.size == dstW * dstH) {
            return composeOutput(original, rawMask, featherRadius, edgeThreshold, showRedOverlay = false)
        }
        val upscaledMask = FloatArray(dstW * dstH)
        val scaleX = (maskWidth - 1).coerceAtLeast(1).toFloat() / (dstW - 1).coerceAtLeast(1).toFloat()
        val scaleY = (maskHeight - 1).coerceAtLeast(1).toFloat() / (dstH - 1).coerceAtLeast(1).toFloat()
        for (y in 0 until dstH) {
            val sy = y * scaleY
            val y0 = sy.toInt().coerceIn(0, maskHeight - 1)
            val y1 = (y0 + 1).coerceAtMost(maskHeight - 1)
            val fy = sy - y0
            val row0 = y0 * maskWidth
            val row1 = y1 * maskWidth
            val dstRow = y * dstW
            for (x in 0 until dstW) {
                val sx = x * scaleX
                val x0 = sx.toInt().coerceIn(0, maskWidth - 1)
                val x1 = (x0 + 1).coerceAtMost(maskWidth - 1)
                val fx = sx - x0
                val v00 = rawMask[row0 + x0]
                val v10 = rawMask[row0 + x1]
                val v01 = rawMask[row1 + x0]
                val v11 = rawMask[row1 + x1]
                val top = v00 + (v10 - v00) * fx
                val bot = v01 + (v11 - v01) * fx
                upscaledMask[dstRow + x] = top + (bot - top) * fy
            }
        }
        val radiusScale = max(dstW.toFloat() / max(1, maskWidth), dstH.toFloat() / max(1, maskHeight))
        val scaledFeather = if (featherRadius > 0) (featherRadius * radiusScale).toInt().coerceIn(1, 60) else 0
        return composeOutput(original, upscaledMask, scaledFeather, edgeThreshold, showRedOverlay = false)
    }
}
