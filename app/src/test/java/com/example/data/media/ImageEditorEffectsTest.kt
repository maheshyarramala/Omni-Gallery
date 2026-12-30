package com.example.data.media

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImageEditorEffectsTest {

    @Test
    fun zeroStrengthEffectsReturnOriginalBitmap() {
        val source = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)

        val result = applyBlurAndSharpen(source, blur = 0f, sharpen = 0f)

        assertSame(source, result)
        source.recycle()
    }

    @Test
    fun blurSoftensHighContrastEdges() {
        val source = Bitmap.createBitmap(3, 1, Bitmap.Config.ARGB_8888).apply {
            setPixels(
                intArrayOf(AndroidColor.BLACK, AndroidColor.WHITE, AndroidColor.WHITE),
                0, 3, 0, 0, 3, 1
            )
        }

        val result = applyBlurAndSharpen(source, blur = 100f, sharpen = 0f)
        val softenedLeft = AndroidColor.red(result.getPixel(0, 0))
        val softenedRight = AndroidColor.red(result.getPixel(2, 0))

        assertNotSame(source, result)
        assertTrue("Dark edge should become lighter", softenedLeft > 0)
        assertTrue("Bright edge should become darker", softenedRight < 255)
        result.recycle()
        source.recycle()
    }

    @Test
    fun sharpenIncreasesEdgeContrast() {
        val source = Bitmap.createBitmap(3, 1, Bitmap.Config.ARGB_8888).apply {
            setPixels(
                intArrayOf(
                    AndroidColor.rgb(0, 0, 0),
                    AndroidColor.rgb(100, 100, 100),
                    AndroidColor.rgb(200, 200, 200)
                ),
                0, 3, 0, 0, 3, 1
            )
        }

        val result = applyBlurAndSharpen(source, blur = 0f, sharpen = 100f)

        assertTrue(
            "Sharpening should increase the bright edge value",
            AndroidColor.red(result.getPixel(2, 0)) > AndroidColor.red(source.getPixel(2, 0))
        )
        result.recycle()
        source.recycle()
    }
}
