package io.github.louisvuittonty.lanjing

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import kotlin.math.roundToInt

val Ink = Color(0xFF19202B)
val Mist = Color(0xFFF2F2F7)
val Pearl = Color(0xFFF7F8FA)
val DockHeight = 64.dp
val LocalListEnd = compositionLocalOf { 84.dp }

fun glassScheme(dark: Boolean): ColorScheme {
    val paper=if(dark) Color(0xFF1C1C1E) else Color.White
    val page=if(dark) Color(0xFF09090B) else Mist
    val ink=if(dark) Pearl else Ink
    val muted=if(dark) Color(0xFFB4BECB) else Color(0xFF596575)
    val well=if(dark) Color(0xFF303641) else Color(0xFFE6EBF1)
    val b=if(dark) darkColorScheme() else lightColorScheme()
    // sRGB, Assets.xcassets/AccentColor (b6)
    val blue=if(dark) Color(0xFF4DABFF) else Color(0xFF0465DD)
    return b.copy(primary=blue,onPrimary=if(dark) Ink else Color.White,primaryContainer=well,onPrimaryContainer=ink,
        secondary=muted,onSecondary=page,secondaryContainer=well,onSecondaryContainer=ink,
        tertiary=muted,onTertiary=page,tertiaryContainer=well,onTertiaryContainer=ink,
        background=page,onBackground=ink,surface=paper,onSurface=ink,surfaceVariant=well,onSurfaceVariant=muted,
        surfaceTint=Color.Transparent,surfaceContainerLowest=page,surfaceContainerLow=paper,
        surfaceContainer=paper,surfaceContainerHigh=paper,surfaceContainerHighest=well,
        outline=muted,outlineVariant=well)
}
val ColorScheme.night get()=background.luminance()<.4f

internal val GlassCardShape=RoundedCornerShape(22.dp)

// Only the background is translucent. Buttons and popups share all three stops.
internal fun glassStops(surface:Color)=listOf(surface.copy(.97f),surface.copy(.76f),surface.copy(.90f))

@Composable internal fun Modifier.glassBackground(shape:Shape=GlassCardShape):Modifier {
    val surface=MaterialTheme.colorScheme.surface
    val brush=remember(surface) { Brush.verticalGradient(glassStops(surface)) }
    return background(brush,shape)
}

@Composable internal fun GlassAlertDialog(
    onDismissRequest:()->Unit, title:@Composable ()->Unit, text:@Composable ()->Unit,
    dismissButton:@Composable ()->Unit, confirmButton:@Composable ()->Unit
) {
    val c=MaterialTheme.colorScheme
    AlertDialog(onDismissRequest=onDismissRequest,modifier=Modifier.glassBackground(),
        shape=GlassCardShape,containerColor=Color.Transparent,tonalElevation=0.dp,
        titleContentColor=c.onSurface,textContentColor=c.onSurfaceVariant,
        title=title,text=text,dismissButton=dismissButton,confirmButton=confirmButton)
}

@Composable fun Modifier.pressBounce(source:MutableInteractionSource):Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed).94f else 1f,spring(dampingRatio=.62f,stiffness=510f),label="glassPress")
    return graphicsLayer { scaleX=scale; scaleY=scale }
}
private fun rim(night:Boolean) = Brush.linearGradient(
    0f to Color.White.copy(if(night) .65f else 1f), .24f to Color.White.copy(.22f),
    .46f to Color.White.copy(.04f), .78f to Color.White.copy(if(night) .32f else .85f),
    1f to Color.White.copy(.12f))

@Composable fun Modifier.glass(shape:Shape=CircleShape):Modifier {
    val c=MaterialTheme.colorScheme
    return shadow(6.dp,shape,ambientColor=Ink.copy(.17f),spotColor=Ink.copy(.24f)).clip(shape)
        .glassBackground(shape)
        .border(1.dp,rim(c.night),shape)
}

@Composable fun Round(icon:ImageVector,name:String,accent:Boolean=false,enabled:Boolean=true,click:()->Unit) {
    val source=remember { MutableInteractionSource() }
    val c=MaterialTheme.colorScheme
    Box(Modifier.size(TopControlSize).pressBounce(source).glass().then(if(accent) Modifier.background(c.primary) else Modifier)
        .clickable(source,null,enabled,role=Role.Button,onClick=click),contentAlignment=Alignment.Center) {
        Icon(icon,name,tint=when { !enabled -> c.onSurfaceVariant.copy(.42f);accent -> c.onPrimary;else -> c.onSurface })
    }
}

@Composable fun SoftButton(title:String,modifier:Modifier=Modifier,enabled:Boolean=true,primary:Boolean=false,click:()->Unit) {
    val source=remember { MutableInteractionSource() }; val c=MaterialTheme.colorScheme
    Box(modifier.graphicsLayer { alpha=if(enabled)1f else .5f }.heightIn(min=46.dp).pressBounce(source).glass().then(if(primary) Modifier.background(c.primary) else Modifier)
        .clickable(source,null,enabled,role=Role.Button,onClick=click).padding(horizontal=14.dp,vertical=9.dp),contentAlignment=Alignment.Center) {
        Text(title,color=if(primary)c.onPrimary else c.primary,fontWeight=FontWeight.SemiBold)
    }
}

// Sample only the local slice (+ blur margin), never the chrome itself.
@Composable fun Modifier.lens(backdrop:GraphicsLayer?,backdropOrigin:Offset,lightAlpha:Float=.62f):Modifier {
    val scheme = MaterialTheme.colorScheme
    val blurred = if (backdrop != null) rememberGraphicsLayer() else null
    var origin by remember { mutableStateOf(Offset.Zero) }
    var positioned by remember { mutableStateOf(false) }
    val blur = if (backdrop != null && blurred != null) Modifier
        .onGloballyPositioned { coordinates ->
            origin = coordinates.positionInRoot()
            positioned = true
        }
        .drawWithCache {
            val radius = 14.dp.toPx()
            val pad = (radius * 3).roundToInt()
            val sampleSize = IntSize(size.width.roundToInt() + pad * 2, size.height.roundToInt() + pad * 2)
            blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
            onDrawWithContent {
                if (positioned && backdrop.size != IntSize.Zero) {
                    val sampleOffset = backdropOrigin - origin + Offset(pad.toFloat(), pad.toFloat())
                    blurred.record(size = sampleSize) {
                        translate(sampleOffset.x, sampleOffset.y) { drawLayer(backdrop) }
                    }
                    translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(blurred) }
                }
                drawContent()
            }
        } else Modifier
    val tint = scheme.surface.copy(alpha = if (backdrop == null) .92f else if (scheme.night) .75f else lightAlpha)
    return shadow(11.dp,CircleShape,ambientColor=Ink.copy(.28f),spotColor=Ink.copy(.42f)).clip(CircleShape)
        .then(blur).background(tint).background(Brush.verticalGradient(listOf(Color.White.copy(.16f),Color.Transparent,scheme.surface.copy(.22f))))
        .border(1.15.dp,rim(scheme.night),CircleShape)
}

private val tabs = listOf("首页","收藏","设置")
private val icons = listOf(Icons.Rounded.Home, Icons.Rounded.Favorite, Icons.Rounded.Settings)
const val SEARCH=3

@Composable fun GlassDock(selected:Int,select:(Int)->Unit,backdrop:GraphicsLayer?,backdropOrigin:Offset,modifier:Modifier) {
    val c=MaterialTheme.colorScheme
    val choose by rememberUpdatedState(select)
    var drag by remember { mutableStateOf<Float?>(null) }
    val position by animateFloatAsState(drag ?: selected.coerceIn(tabs.indices).toFloat(),spring(.76f,520f),label="dock")
    val scale by animateFloatAsState(if(drag!=null)1.09f else 1f,spring(.54f,420f),label="lift")
    Row(modifier.fillMaxWidth().height(DockHeight),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().lens(backdrop,backdropOrigin).padding(5.dp)
            .pointerInput(Unit) {
                fun track(x:Float) { drag=(tabs.size*x/size.width-.5f).coerceIn(0f,tabs.lastIndex.toFloat()) }
                detectDragGestures(onDragStart={track(it.x)},onDragCancel={drag=null},onDragEnd={
                    drag?.let { choose(it.roundToInt()) }; drag=null
                }) { change,_ -> change.consume(); track(change.position.x) }
            }) {
            val slot=maxWidth/tabs.size
            if(selected!=SEARCH || drag!=null) Box(Modifier.width(slot).fillMaxHeight()
                .offset { IntOffset((position*slot.toPx()).roundToInt(),0) }
                .graphicsLayer { scaleX=scale;scaleY=scale }
                .shadow(3.dp,CircleShape,spotColor=Ink.copy(.3f))
                .background(if(c.night) Color(0xff40434b) else Color.White,CircleShape).border(1.dp,rim(c.night),CircleShape))
            Row(Modifier.fillMaxSize().selectableGroup()) {
                tabs.forEachIndexed { i,title ->
                    val source=remember { MutableInteractionSource() }
                    val active=(drag?.roundToInt() ?: selected)==i
                    val ink=if(active)c.primary else c.onSurface
                    Column(Modifier.weight(1f).fillMaxHeight().pressBounce(source)
                        .selectable(active,source,null,role=Role.Tab,onClick={select(i)}),
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                        Icon(icons[i],null,Modifier.size(24.dp),ink)
                        Text(title,color=ink,fontSize=11.sp,lineHeight=14.sp,maxLines=1,fontWeight=FontWeight.SemiBold)
                    }
                }
            }
        }
        val source=remember { MutableInteractionSource() }
        Box(Modifier.size(DockHeight).pressBounce(source).lens(backdrop,backdropOrigin)
            .selectable(selected==SEARCH,source,null,role=Role.Tab,onClick={select(SEARCH)}),contentAlignment=Alignment.Center) {
            Icon(Icons.Rounded.Search,"搜索",Modifier.size(30.dp),if(selected==SEARCH)c.primary else c.onSurface)
        }
    }
}
