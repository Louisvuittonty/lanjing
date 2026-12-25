package io.github.louisvuittonty.lanjing

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.pow

private val looks=listOf("无","增强","暮金","胶片","冷调","墨影")
private data class Style(val look:Int=0,val light:Float=0f,val saturation:Float=1f,val mirror:Boolean=false,val turns:Int=0) {
    fun paint():Paint {
        val power=2f.pow(light)
        val sat=when(look){1->1.26f;3->.74f;5->0f;else->1f}
        val rgb=when(look){
            1->floatArrayOf(1.06f,1.06f,1.06f,-6f)
            2->floatArrayOf(1.14f,1.01f,.83f,2f)
            3->floatArrayOf(.94f,.92f,.86f,16f)
            4->floatArrayOf(.89f,.99f,1.14f,0f)
            5->floatArrayOf(1.2f,1.2f,1.2f,-22f)
            else->floatArrayOf(1f,1f,1f,0f)
        }
        val cm=ColorMatrix().apply {
            setSaturation(sat*saturation)
            postConcat(ColorMatrix(floatArrayOf(
                power*rgb[0],0f,0f,0f,rgb[3], 0f,power*rgb[1],0f,0f,rgb[3],
                0f,0f,power*rgb[2],0f,rgb[3], 0f,0f,0f,1f,0f)))
        }
        return Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {colorFilter=ColorMatrixColorFilter(cm)}
    }
}
private fun AndroidCanvas.render(bmp:Bitmap,crop:Frame,offset:Offset,style:Style,w:Float,h:Float) {
    val stack=save()
    clipRect(0f,0f,w,h)
    translate(w*(.5f+offset.x),h*(.5f+offset.y))
    scale(w/crop.width*(if(style.mirror)-1f else 1f),h/crop.height)
    rotate(90f*style.turns)
    drawBitmap(bmp,-bmp.width/2f,-bmp.height/2f,style.paint())
    restoreToCount(stack)
}
private fun export(dir:File,bmp:Bitmap,crop:Frame,offset:Offset,style:Style):File {
    dir.mkdirs()
    dir.listFiles()?.filter { System.currentTimeMillis()-it.lastModified()>86400000L }?.forEach { it.delete() }
    val out=Bitmap.createBitmap(crop.width,crop.height,Bitmap.Config.ARGB_8888)
    try {
        AndroidCanvas(out).render(bmp,crop,offset,style,crop.width.toFloat(),crop.height.toFloat())
        val file=File.createTempFile("Lanjing-",".jpg",dir)
        file.outputStream().use { check(out.compress(Bitmap.CompressFormat.JPEG,94,it)) }
        return file
    } finally {out.recycle()}
}

@Composable fun Editor(w:Wall,s:Store,watch:Boolean,close:()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var style by remember { mutableStateOf(Style()) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var choice by remember { mutableIntStateOf(if(watch)2 else 0) }
    var filters by remember { mutableStateOf(false) }
    var clock by remember { mutableStateOf(watch) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    fun resetCrop(){zoom=1f;pan=Offset.Zero}
    BackHandler { if(!busy) close() }
    LaunchedEffect(retry) {
        failed=false
        try {
            val path=original(s.context,w).absolutePath
            source=withContext(Dispatchers.IO) {
                val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                BitmapFactory.decodeFile(path,bounds)
                val opts=BitmapFactory.Options()
                while(maxOf(bounds.outWidth,bounds.outHeight)/opts.inSampleSize>4096 || bounds.outWidth.toLong()*bounds.outHeight/opts.inSampleSize/opts.inSampleSize>6000000L) opts.inSampleSize*=2
                requireNotNull(BitmapFactory.decodeFile(path,opts))
            }
        } catch(e:CancellationException){throw e} catch(_:Exception){failed=true}
    }
    MaterialTheme(colorScheme=glassScheme(true)) {
        Surface(Modifier.fillMaxSize(),color=Color.Black,contentColor=Color.White) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val bmp=source
                val odd=style.turns%2==1
                val width=(if(odd)bmp?.height else bmp?.width) ?: 1
                val height=(if(odd)bmp?.width else bmp?.height) ?: 1
                val ratio=when(choice){0->width.toFloat()/height;1->maxWidth/maxHeight;2->396f/484f;else->1f}
                val crop=frame(width,height,ratio,zoom)
                fun limit(pt:Offset,f:Frame)=Offset(pt.x.coerceIn(-f.limitX,f.limitX),pt.y.coerceIn(-f.limitY,f.limitY))
                val offset=limit(pan,crop)
                fun output(share:Boolean) {
                    if(bmp==null || busy || !s.visible(w)) return
                    busy=true
                    val settings=style
                    scope.launch {
                        try {
                            val file=withContext(Dispatchers.IO){export(File(context.cacheDir,"edits"),bmp,crop,offset,settings)}
                            if(!s.visible(w)){file.delete();return@launch}
                            if(share) {
                                val uri=FileProvider.getUriForFile(context,"${context.packageName}.edits",file)
                                val intent=Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM,uri)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                context.startActivity(Intent.createChooser(intent,"分享编辑后的图片"))
                            } else {
                                try {saveImage(s.context,file);msg="编辑结果已另存到图片目录"} finally {file.delete()}
                            }
                        } catch(e:CancellationException){throw e} catch(_:Exception){msg="导出失败，请检查存储空间或分享应用"}
                        finally { busy=false }
                    }
                }
                val compact=maxHeight<520.dp
                Column(Modifier.fillMaxSize().windowInsetsPadding(safeChrome()).padding(horizontal=10.dp,vertical=5.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                        Round(Icons.Rounded.Close,"关闭编辑器",enabled=!busy,click=close)
                        Text("编辑壁纸",Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=17.sp)
                        Round(Icons.Rounded.Share,"分享编辑后的图片",enabled=bmp!=null && !busy){output(true)}
                        SoftButton("保存",enabled=bmp!=null && !busy,primary=true){output(false)}
                    }
                    Box(Modifier.fillMaxWidth().weight(1f),contentAlignment=Alignment.Center) {
                        if(bmp!=null) {
                            val shape=if(choice==2)RoundedCornerShape(22) else RoundedCornerShape(12.dp)
                            Box(Modifier.aspectRatio(ratio).clip(shape).border(1.dp,Color.White.copy(.4f),shape)
                                .pointerInput(Unit){detectTapGestures(onDoubleTap={resetCrop()})}
                                .pointerInput(ratio,bmp,style.turns){detectTransformGestures { _,delta,z,_ ->
                                    zoom=(zoom*z).coerceIn(1f,8f)
                                    pan=limit(pan+Offset(delta.x/size.width,delta.y/size.height),frame(width,height,ratio,zoom))
                                }}) {
                                Canvas(Modifier.fillMaxSize().semantics { contentDescription="裁剪画布，拖动构图，双击复位" }) {
                                    drawContext.canvas.nativeCanvas.render(bmp,crop,offset,style,size.width,size.height)
                                }
                                if(clock)ClockPreview(Modifier.align(Alignment.BottomEnd))
                            }
                        }
                        if(failed)SoftButton("重新加载"){retry++} else if(bmp==null || busy)CircularProgressIndicator()
                    }
                    if(!compact) Row {
                        Text(if(clock)"时钟和圆角仅供预览" else "拖动构图 · 双指缩放 · 双击复位",Modifier.weight(1f),color=Color.LightGray,fontSize=12.sp)
                        Text("${crop.width} × ${crop.height}",fontSize=12.sp)
                    }
                    Column(Modifier.heightIn(max=if(compact)124.dp else 226.dp).verticalScroll(rememberScrollState()),horizontalAlignment=Alignment.CenterHorizontally) {
                        if(filters) {
                            Strip(looks,style.look){style=style.copy(look=it)}
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Icon(Icons.Rounded.WbSunny,"曝光")
                                Slider(style.light,{style=style.copy(light=it)},Modifier.weight(1f).semantics { contentDescription="曝光" },valueRange=-1f..1f,steps=39)
                                Text("%.2f".format(style.light),fontSize=12.sp)
                            }
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Palette,"饱和度")
                                Slider(style.saturation,{style=style.copy(saturation=it)},Modifier.weight(1f).semantics { contentDescription="饱和度" },valueRange=0f..2f)
                                Text("${(style.saturation*100).toInt()}%",fontSize=12.sp)
                            }
                        } else Strip(listOf("原始","屏幕","手表","方形"),choice){choice=it;resetCrop()}
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.SpaceEvenly) {
                        val icons=listOf(Icons.Rounded.Crop,Icons.Rounded.FilterVintage,Icons.Rounded.RotateRight,Icons.Rounded.Flip,Icons.Rounded.Schedule,Icons.Rounded.RestartAlt)
                        listOf("裁剪","滤镜","旋转","翻转","时钟","重置").forEachIndexed { i,label ->
                            val active=when(i){0->!filters;1->filters;3->style.mirror;4->clock;else->false}
                            val ink=if(active)MaterialTheme.colorScheme.primary else Color.White
                            Column(Modifier.width(50.dp).heightIn(min=48.dp).clip(CircleShape).clickable(role=Role.Button) {
                                when(i){
                                    0->filters=false
                                    1->filters=true
                                    2->{style=style.copy(turns=(style.turns+1)%4);resetCrop()}
                                    3->style=style.copy(mirror=!style.mirror)
                                    4->clock=!clock
                                    5->{resetCrop();style=Style();clock=watch;choice=if(watch)2 else 0;filters=false}
                                }
                            }.semantics { selected=active },horizontalAlignment=Alignment.CenterHorizontally) {
                                Icon(icons[i],null,tint=ink);Text(label,color=ink,fontSize=11.sp)
                            }
                        }
                    }
                }
                if(msg!="")AlertDialog(onDismissRequest={msg=""},text={Text(msg)},confirmButton={TextButton({msg=""}){Text("好")}})
            }
        }
    }
}
