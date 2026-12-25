package io.github.louisvuittonty.lanjing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal fun defaultPurityRailExpanded()=false
internal fun isSimilarSwipe(pinch:Boolean, zoom:Float, travel:Offset, threshold:Float) =
    !pinch && zoom==1f && travel.y < -threshold && -travel.y > abs(travel.x)*1.4f

// Give otherwise inert glass (including whitespace around its buttons) its own
// hit target. Do not consume events from interactive descendants.
@Composable internal fun Modifier.relatedHeaderGlass():Modifier {
    val c=MaterialTheme.colorScheme
    val shape=RoundedCornerShape(28.dp)
    return clip(shape).background(Brush.verticalGradient(listOf(c.surface.copy(.86f),c.surface.copy(.64f),c.surface.copy(.76f))))
        .border(1.dp,Color.White.copy(if(c.night).35f else .68f),shape)
}

internal fun Modifier.shieldTouches()=pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

@Composable internal fun RelatedSurface(back:()->Unit, content:@Composable ()->Unit) {
    val scheme=MaterialTheme.colorScheme
    SystemBarIcons(!scheme.night)
    val top=WindowInsets.statusBars.union(WindowInsets.displayCutout)
    val safe=safeChrome()
    val side=safe.only(WindowInsetsSides.Horizontal)
    val tint=scheme.background.copy(alpha=.74f)
    // Measure the fixed header first, even on the first frame and at large font
    // scales. Only the grid's scrollable content padding reserves vertical space.
    SubcomposeLayout(Modifier.fillMaxSize().background(scheme.background).shieldTouches()) { constraints ->
        val header=subcompose("header") {
            Box(Modifier.fillMaxWidth().windowInsetsPadding(side).padding(horizontal=16.dp)) {
                Box(Modifier.relatedHeaderGlass().shieldTouches().padding(horizontal=2.dp)) {
                    PageHeader("相似壁纸",back)
                }
            }
        }.single().measure(constraints.copy(minHeight=0))
        val padding=homeGridPadding(top,safe,this,header.height.toDp(),hasDock=false)
        val headerY=top.getTop(this)+MenuTop.roundToPx()
        val statusHeight=headerY.toDp()
        val navHeight=safe.getBottom(this).toDp()
        val body=subcompose("body") {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().windowInsetsPadding(side).padding(horizontal=16.dp)) {
                    CompositionLocalProvider(LocalGridPadding provides padding) { content() }
                }
                // Transparent ramps protect the real system icons; no solid bands.
                Box(Modifier.fillMaxWidth().height(statusHeight)
                    .background(Brush.verticalGradient(0f to tint, .55f to tint.copy(alpha=.48f), 1f to Color.Transparent)))
                if(navHeight>0.dp) Box(Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                    .fillMaxWidth().height(navHeight).background(Brush.verticalGradient(listOf(Color.Transparent,tint))))
            }
        }.single().measure(constraints)
        layout(body.width,body.height) {
            body.place(0,0)
            header.place(0,headerY)
        }
    }
}
