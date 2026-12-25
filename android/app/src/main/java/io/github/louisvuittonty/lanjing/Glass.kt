package io.github.louisvuittonty.lanjing

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

val Ink = Color(0xFF19202B)
val Mist = Color(0xFFF2F4F7)
val Pearl = Color(0xFFF7F8FA)
val DockHeight = 60.dp
val LocalListEnd = compositionLocalOf { 84.dp }

fun glassScheme(dark: Boolean): ColorScheme {
    val paper=if(dark) Color(0xFF20242C) else Color.White
    val page=if(dark) Color(0xFF101217) else Mist
    val ink=if(dark) Pearl else Ink
    val muted=if(dark) Color(0xFFB4BECB) else Color(0xFF596575)
    val well=if(dark) Color(0xFF303641) else Color(0xFFE6EBF1)
    val b=if(dark) darkColorScheme() else lightColorScheme()
    return b.copy(primary=ink,onPrimary=page,primaryContainer=well,onPrimaryContainer=ink,
        secondary=muted,onSecondary=page,secondaryContainer=well,onSecondaryContainer=ink,
        tertiary=muted,onTertiary=page,tertiaryContainer=well,onTertiaryContainer=ink,
        background=page,onBackground=ink,surface=paper,onSurface=ink,surfaceVariant=well,onSurfaceVariant=muted,
        surfaceTint=Color.Transparent,surfaceContainerLowest=page,surfaceContainerLow=paper,
        surfaceContainer=paper,surfaceContainerHigh=paper,surfaceContainerHighest=well,
        outline=muted,outlineVariant=well)
}
val ColorScheme.night get()=background.luminance()<.4f

@Composable fun Modifier.pressBounce(source:MutableInteractionSource):Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed).94f else 1f,spring(stiffness=620f),label="glassPress")
    return graphicsLayer { scaleX=scale; scaleY=scale }
}
@Composable fun Modifier.glass(shape:Shape=CircleShape):Modifier {
    val night=MaterialTheme.colorScheme.night
    val base=MaterialTheme.colorScheme.surface
    return shadow(7.dp,shape,ambientColor=Ink.copy(.22f),spotColor=Ink.copy(.28f)).clip(shape)
        .background(Brush.verticalGradient(listOf(base.copy(.97f),base.copy(.84f))))
        .border(1.dp,Brush.linearGradient(listOf(Color.White.copy(if(night).30f else .95f),Color.White.copy(.07f),Color.White.copy(.65f))),shape)
}
@Composable fun GlassActions(modifier:Modifier=Modifier,body:@Composable RowScope.()->Unit) {
    Row(modifier.glass().padding(horizontal=2.dp),verticalAlignment=Alignment.CenterVertically,content=body)
}
@Composable fun GlassAction(icon:ImageVector,name:String,click:()->Unit) {
    val source=remember { MutableInteractionSource() }
    IconButton(click,Modifier.pressBounce(source),interactionSource=source) { Icon(icon,name,tint=MaterialTheme.colorScheme.onSurface) }
}
@Composable fun SoftButton(title:String,modifier:Modifier=Modifier,enabled:Boolean=true,primary:Boolean=false,click:()->Unit) {
    val source=remember { MutableInteractionSource() }; val c=MaterialTheme.colorScheme
    Button(click,modifier.pressBounce(source),enabled=enabled,interactionSource=source,
        colors=ButtonDefaults.buttonColors(containerColor=if(primary)c.onSurface else c.surfaceVariant,contentColor=if(primary)c.surface else c.onSurface),
        contentPadding=PaddingValues(horizontal=16.dp,vertical=11.dp)) { Text(title,fontWeight=FontWeight.SemiBold) }
}
@Composable fun Group(name:String,body:@Composable ColumnScope.()->Unit) {
    Text(name,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp,fontWeight=FontWeight.SemiBold,
        modifier=Modifier.padding(start=12.dp,top=18.dp,bottom=8.dp))
    val shape=RoundedCornerShape(25.dp)
    Column(Modifier.fillMaxWidth().shadow(3.dp,shape).background(MaterialTheme.colorScheme.surface,shape).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(9.dp),content=body)
}
