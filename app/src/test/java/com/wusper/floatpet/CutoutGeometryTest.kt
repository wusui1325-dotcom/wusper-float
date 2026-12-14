package com.wusper.floatpet

import com.wusper.floatpet.engine.CutoutProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CutoutGeometryTest {

    @Test
    fun trimTransparentMarginsCropsOuterBlankSpace() {
        val w = 100
        val h = 100
        val alphas = IntArray(w * h) { 0 }
        for (y in 20..59) {
            for (x in 30..49) {
                alphas[y * w + x] = 255
            }
        }
        val rect = CutoutProcessor.computeTrimBoundsFromAlpha(alphas, w, h, alphaThreshold = 8, paddingPx = 2)
        assertNotNull(rect)
        assertEquals(28, rect!!.left)
        assertEquals(18, rect.top)
        assertEquals(51, rect.right)
        assertEquals(61, rect.bottom)
    }

    @Test
    fun trimTransparentMarginsReturnsNullForFullyTransparent() {
        val alphas = IntArray(40 * 40) { 0 }
        assertNull(CutoutProcessor.computeTrimBoundsFromAlpha(alphas, 40, 40))
    }

    @Test
    fun solidOpaqueImageSkipsIrregularBands() {
        val alphas = IntArray(80 * 80) { 255 }
        val bands = CutoutProcessor.computeHitBandsFromAlpha(alphas, 80, 80)
        assertTrue(bands.isEmpty())
    }

    @Test
    fun irregularLShapeExcludesEmptyTopRightQuadrant() {
        val w = 100
        val h = 100
        val alphas = IntArray(w * h) { 0 }
        // Vertical stem on left (x: 0..29, y: 0..99) + horizontal foot on bottom (x: 0..99, y: 70..99)
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (x < 30 || y >= 70) {
                    alphas[y * w + x] = 255
                }
            }
        }
        val bands = CutoutProcessor.computeHitBandsFromAlpha(alphas, w, h, bands = 10)
        assertTrue(bands.size >= 2)
        // Top-right corner (0.8, 0.2) must NOT be covered by any hit band
        val hitsTopRight = bands.any { 0.8f in it.left..it.right && 0.2f in it.top..it.bottom }
        assertTrue(!hitsTopRight)
        // Stem (0.15, 0.2) and bottom-right foot (0.8, 0.85) MUST be covered
        assertTrue(bands.any { 0.15f in it.left..it.right && 0.2f in it.top..it.bottom })
        assertTrue(bands.any { 0.8f in it.left..it.right && 0.85f in it.top..it.bottom })
    }
}
