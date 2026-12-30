package com.example.data.media

import android.graphics.PointF
import androidx.exifinterface.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExifOrientationMatrixTest {

    @Test
    fun allExifOrientationsKeepExpectedImageBounds() {
        val orientations = listOf(
            ExifInterface.ORIENTATION_NORMAL to false,
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL to false,
            ExifInterface.ORIENTATION_ROTATE_180 to false,
            ExifInterface.ORIENTATION_FLIP_VERTICAL to false,
            ExifInterface.ORIENTATION_TRANSPOSE to true,
            ExifInterface.ORIENTATION_ROTATE_90 to true,
            ExifInterface.ORIENTATION_TRANSVERSE to true,
            ExifInterface.ORIENTATION_ROTATE_270 to true
        )

        orientations.forEach { (orientation, swapsDimensions) ->
            val points = floatArrayOf(
                0f, 0f,
                100f, 0f,
                0f, 60f,
                100f, 60f
            )
            exifOrientationMatrix(orientation).mapPoints(points)

            val xs = points.filterIndexed { index, _ -> index % 2 == 0 }
            val ys = points.filterIndexed { index, _ -> index % 2 == 1 }
            val mappedWidth = xs.maxOrNull()!! - xs.minOrNull()!!
            val mappedHeight = ys.maxOrNull()!! - ys.minOrNull()!!

            assertEquals(
                "Unexpected mapped width for EXIF orientation $orientation",
                if (swapsDimensions) 60f else 100f,
                mappedWidth,
                0.001f
            )
            assertEquals(
                "Unexpected mapped height for EXIF orientation $orientation",
                if (swapsDimensions) 100f else 60f,
                mappedHeight,
                0.001f
            )
        }
    }

    @Test
    fun undefinedOrientationLeavesImageUnchanged() {
        val points = floatArrayOf(0f, 0f, 100f, 60f)

        exifOrientationMatrix(ExifInterface.ORIENTATION_UNDEFINED).mapPoints(points)

        assertEquals(0f, points[0], 0.001f)
        assertEquals(0f, points[1], 0.001f)
        assertEquals(100f, points[2], 0.001f)
        assertEquals(60f, points[3], 0.001f)
    }
}
