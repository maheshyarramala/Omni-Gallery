package com.example.ui.screens

import com.example.data.media.CropAspectRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropAspectRatioTest {
    @Test
    fun freeRatioUsesFullImage() {
        val rect = cropRectForRatio(CropAspectRatio.FREE.ratio, 4f / 3f)
        assertEquals(0f, rect.left, 0.0001f)
        assertEquals(0f, rect.top, 0.0001f)
        assertEquals(1f, rect.right, 0.0001f)
        assertEquals(1f, rect.bottom, 0.0001f)
    }

    @Test
    fun landscapeImageGetsCenteredSquareCrop() {
        val rect = cropRectForRatio(CropAspectRatio.SQUARE.ratio, 2f)
        assertEquals(0.25f, rect.left, 0.0001f)
        assertEquals(0f, rect.top, 0.0001f)
        assertEquals(0.75f, rect.right, 0.0001f)
        assertEquals(1f, rect.bottom, 0.0001f)
    }

    @Test
    fun portraitImageGetsCenteredLandscapeCrop() {
        val rect = cropRectForRatio(CropAspectRatio.FOUR_THREE.ratio, 0.75f)
        assertEquals(0f, rect.left, 0.0001f)
        assertEquals(0.21875f, rect.top, 0.0001f)
        assertEquals(1f, rect.right, 0.0001f)
        assertEquals(0.78125f, rect.bottom, 0.0001f)
    }

    @Test
    fun everyPresetProducesValidNormalizedBounds() {
        val imageRatios = listOf(0.45f, 0.75f, 1f, 1.5f, 2.4f)
        imageRatios.forEach { imageRatio ->
            CropAspectRatio.entries.forEach { preset ->
                val rect = cropRectForRatio(preset.ratio, imageRatio)
                assertTrue(rect.left >= 0f && rect.top >= 0f)
                assertTrue(rect.right <= 1f && rect.bottom <= 1f)
                assertTrue(rect.right > rect.left && rect.bottom > rect.top)
            }
        }
    }
}
