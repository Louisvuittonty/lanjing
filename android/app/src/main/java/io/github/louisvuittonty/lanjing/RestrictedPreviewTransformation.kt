package io.github.louisvuittonty.lanjing

import android.graphics.Bitmap
import coil3.size.Size
import coil3.transform.Transformation
import kotlin.math.max
import kotlin.math.min

/** CPU fallback for API 26–30, where Compose Modifier.blur is unavailable. */
class RestrictedPreviewTransformation : Transformation() {
    override val cacheKey = "lanjing.restricted-preview-box-blur.v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val scale = min(1f, 180f / max(input.width, input.height))
        val w = max(1, (input.width * scale).toInt())
        val h = max(1, (input.height * scale).toInt())
        val small = Bitmap.createScaledBitmap(input, w, h, true)
        var pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        // Three separable box passes approximate Gaussian blur while bounding work to 180px.
        repeat(3) {
            pixels = boxPass(pixels, w, h, horizontal = true)
            pixels = boxPass(pixels, w, h, horizontal = false)
        }
        val blurred = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        blurred.setPixels(pixels, 0, w, 0, 0, w, h)
        return if (w == input.width && h == input.height) blurred
            else Bitmap.createScaledBitmap(blurred, input.width, input.height, true)
    }

    private fun boxPass(src: IntArray, w: Int, h: Int, horizontal: Boolean): IntArray {
        val dst = IntArray(src.size)
        val radius = 8
        val lines = if (horizontal) h else w
        val length = if (horizontal) w else h
        for (line in 0 until lines) {
            var a=0L; var r=0L; var g=0L; var b=0L; var count=0
            for (p in -radius..radius) if (p in 0 until length) {
                val i = if (horizontal) line*w+p else p*w+line
                val c=src[i]; a += c ushr 24; r += (c ushr 16) and 255; g += (c ushr 8) and 255; b += c and 255; count++
            }
            for (p in 0 until length) {
                val i=if (horizontal) line*w+p else p*w+line
                dst[i]=((a/count).toInt() shl 24) or ((r/count).toInt() shl 16) or ((g/count).toInt() shl 8) or (b/count).toInt()
                val remove=p-radius; val add=p+radius+1
                if (remove in 0 until length) {
                    val c=src[if(horizontal) line*w+remove else remove*w+line]
                    a-=c ushr 24; r-=(c ushr 16) and 255; g-=(c ushr 8) and 255; b-=c and 255; count--
                }
                if (add in 0 until length) {
                    val c=src[if(horizontal) line*w+add else add*w+line]
                    a+=c ushr 24; r+=(c ushr 16) and 255; g+=(c ushr 8) and 255; b+=c and 255; count++
                }
            }
        }
        return dst
    }
}
