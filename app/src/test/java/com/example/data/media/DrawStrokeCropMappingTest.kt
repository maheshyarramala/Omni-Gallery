package com.example.data.media

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class DrawStrokeCropMappingTest {
    @Test
    fun mapsStrokePointsIntoCropLocalCoordinates() {
        val stroke = DrawStroke(
            points = listOf(Offset(0.25f, 0.25f), Offset(0.5f, 0.75f)),
            color = Color.Red,
            strokeWidthFraction = 0.01f
        )
        val crop = NormalizedCropRect(0.25f, 0.25f, 0.75f, 0.75f)

        val mapped = mapStrokeToCrop(stroke, crop, sourceWidth = 1000, sourceHeight = 800)

        assertEquals(0f, mapped.points[0].x, 0.0001f)
        assertEquals(0f, mapped.points[0].y, 0.0001f)
        assertEquals(0.5f, mapped.points[1].x, 0.0001f)
        assertEquals(1f, mapped.points[1].y, 0.0001f)
    }

    @Test
    fun preservesStrokeWidthRelativeToOriginalImageAfterCrop() {
        val stroke = DrawStroke(listOf(Offset(0.5f, 0.5f)), Color.Red, 0.01f)
        val crop = NormalizedCropRect(0.25f, 0.25f, 0.75f, 0.75f)

        val mapped = mapStrokeToCrop(stroke, crop, sourceWidth = 1000, sourceHeight = 800)

        assertEquals(0.02f, mapped.strokeWidthFraction, 0.0001f)
    }
}
