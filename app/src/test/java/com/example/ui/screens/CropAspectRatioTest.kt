package com.example.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.example.data.media.CropAspectRatio
import com.example.data.media.DrawStroke
import com.example.data.media.NormalizedCropRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun rotateAndFlipCropRectMatchVisualTransforms() {
        val rect = NormalizedCropRect(left = 0.1f, top = 0.2f, right = 0.6f, bottom = 0.5f)
        val rotated = rotateCropRect90Cw(rect)
        assertEquals(0.5f, rotated.left, 0.0001f)
        assertEquals(0.1f, rotated.top, 0.0001f)
        assertEquals(0.8f, rotated.right, 0.0001f)
        assertEquals(0.6f, rotated.bottom, 0.0001f)

        val flippedH = flipCropRectHorizontal(rect)
        assertEquals(0.4f, flippedH.left, 0.0001f)
        assertEquals(0.2f, flippedH.top, 0.0001f)
        assertEquals(0.9f, flippedH.right, 0.0001f)
        assertEquals(0.5f, flippedH.bottom, 0.0001f)

        val flippedV = flipCropRectVertical(rect)
        assertEquals(0.1f, flippedV.left, 0.0001f)
        assertEquals(0.5f, flippedV.top, 0.0001f)
        assertEquals(0.6f, flippedV.right, 0.0001f)
        assertEquals(0.8f, flippedV.bottom, 0.0001f)
    }

    @Test
    fun fourClockwiseRotationsReturnOriginalCropRectAndStroke() {
        val rect = NormalizedCropRect(left = 0.1f, top = 0.25f, right = 0.55f, bottom = 0.7f)
        var rotated = rect
        repeat(4) { rotated = rotateCropRect90Cw(rotated) }
        assertEquals(rect.left, rotated.left, 0.0001f)
        assertEquals(rect.top, rotated.top, 0.0001f)
        assertEquals(rect.right, rotated.right, 0.0001f)
        assertEquals(rect.bottom, rotated.bottom, 0.0001f)

        var stroke = DrawStroke(listOf(Offset(0.2f, 0.3f), Offset(0.8f, 0.4f)), Color.Red, 0.02f)
        repeat(4) { stroke = transformStrokeForRotation90Cw(stroke) }
        assertEquals(0.2f, stroke.points[0].x, 0.0001f)
        assertEquals(0.3f, stroke.points[0].y, 0.0001f)
        assertEquals(0.8f, stroke.points[1].x, 0.0001f)
        assertEquals(0.4f, stroke.points[1].y, 0.0001f)
    }

    @Test
    fun cornerDragPreservesPresetAspectRatio() {
        val imageRatio = 2f
        val initial = cropRectForRatio(CropAspectRatio.SQUARE.ratio, imageRatio)
        val (updated, clearPreset) = updateCropRectForDrag(
            old = initial,
            dragMode = "br",
            dx = -0.1f,
            dy = -0.05f,
            targetRatio = CropAspectRatio.SQUARE.ratio,
            imageRatio = imageRatio
        )
        assertFalse(clearPreset)
        val pixelAspect = ((updated.right - updated.left) / (updated.bottom - updated.top)) * imageRatio
        assertEquals(1f, pixelAspect, 0.001f)
        assertEquals(initial.left, updated.left, 0.0001f)
        assertEquals(initial.top, updated.top, 0.0001f)
    }

    @Test
    fun edgeDragWithPresetSwitchesToFreeRatio() {
        val imageRatio = 1.5f
        val initial = cropRectForRatio(CropAspectRatio.FOUR_THREE.ratio, imageRatio)
        val (updated, clearPreset) = updateCropRectForDrag(
            old = initial,
            dragMode = "right",
            dx = -0.2f,
            dy = 0f,
            targetRatio = CropAspectRatio.FOUR_THREE.ratio,
            imageRatio = imageRatio
        )
        assertTrue(clearPreset)
        assertTrue(updated.right < initial.right)
        assertEquals(initial.top, updated.top, 0.0001f)
        assertEquals(initial.bottom, updated.bottom, 0.0001f)
    }

    @Test
    fun moveDragClampsInsideImageBoundsWithoutResizing() {
        val initial = NormalizedCropRect(0.2f, 0.3f, 0.6f, 0.7f)
        val (moved, clearPreset) = updateCropRectForDrag(
            old = initial,
            dragMode = "move",
            dx = 0.8f,
            dy = -0.8f,
            targetRatio = 1f,
            imageRatio = 1f
        )
        assertFalse(clearPreset)
        assertEquals(0.6f, moved.left, 0.0001f)
        assertEquals(1f, moved.right, 0.0001f)
        assertEquals(0f, moved.top, 0.0001f)
        assertEquals(0.4f, moved.bottom, 0.0001f)
    }

    @Test
    fun hasUnsavedEditsDetectsAnyChangeFromBaseline() {
        val baseline = com.example.data.media.EditorTransformState()
        assertFalse(hasUnsavedEdits(baseline, baseline))
        assertTrue(hasUnsavedEdits(baseline.copy(rotationDegrees = 90), baseline))
        assertTrue(hasUnsavedEdits(baseline.copy(filter = com.example.data.media.EditorFilter.BW), baseline))
        assertTrue(hasUnsavedEdits(baseline.copy(brightness = 15f), baseline))
        assertTrue(hasUnsavedEdits(baseline.copy(blur = 20f), baseline))
        assertTrue(
            hasUnsavedEdits(
                baseline.copy(
                    strokes = listOf(DrawStroke(listOf(Offset(0.1f, 0.1f), Offset(0.5f, 0.5f)), Color.White, 0.02f))
                ),
                baseline
            )
        )
    }
}
