package io.github.louisvuittonty.lanjing

import kotlin.math.*

/** Crop math in rotated image pixels. Pan is a fraction of the viewport. */
data class Frame(val width:Int,val height:Int,val limitX:Float,val limitY:Float)
fun frame(width:Int,height:Int,ratio:Float,zoom:Float):Frame {
    require(width>0 && height>0 && ratio>0 && zoom>=1)
    val w=(min(width.toFloat(),height*ratio)/zoom).roundToInt().coerceIn(1,width)
    val h=(min(height.toFloat(),width/ratio)/zoom).roundToInt().coerceIn(1,height)
    return Frame(w,h,(width-w)*.5f/w,(height-h)*.5f/h)
}
