package io.github.louisvuittonty.lanjing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

@Composable
fun Editor(w: Wall, s: Store, watch:Boolean, close: () -> Unit) {
    var source by remember(w.id) { mutableStateOf<Bitmap?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var viewportW by remember { mutableFloatStateOf(1f) }
    var viewportH by remember { mutableFloatStateOf(1f) }
    var brightness by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = close)
    LaunchedEffect(w.id) {
        try { val file = original(s.context, w); source = withContext(Dispatchers.IO) { val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            BitmapFactory.decodeFile(file.absolutePath,bounds)
            val opts=BitmapFactory.Options()
            while(maxOf(bounds.outWidth,bounds.outHeight)/opts.inSampleSize>4096 || bounds.outWidth.toLong()*bounds.outHeight/opts.inSampleSize/opts.inSampleSize>6000000L) opts.inSampleSize*=2
            BitmapFactory.decodeFile(file.absolutePath,opts) }; if (source == null) message = "无法解码原图" }
        catch (e: Exception) { message = e.message ?: "原图加载失败" }
    }
    val bmp = source
    Box(Modifier.fillMaxSize().background(Color(0xff101217))) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime))) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = close) { Icon(Icons.Rounded.Close, "关闭", tint = Color.White) }
                Text("裁剪与调色", Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                TextButton(enabled = bmp != null && !busy, onClick = {
                    val originalBmp = bmp ?: return@TextButton
                    busy = true; message = null
                    scope.launch {
                        try {
                            val out = withContext(Dispatchers.Default) {
                                val base = max(viewportW / originalBmp.width, viewportH / originalBmp.height)
                                val scale = (base * zoom).coerceAtLeast(.0001f)
                                val sw = (viewportW / scale).toInt().coerceIn(1, originalBmp.width)
                                val sh = (viewportH / scale).toInt().coerceIn(1, originalBmp.height)
                                val cx = originalBmp.width / 2f - panX / scale
                                val cy = originalBmp.height / 2f - panY / scale
                                val left = (cx - sw / 2f).toInt().coerceIn(0, originalBmp.width - sw)
                                val top = (cy - sh / 2f).toInt().coerceIn(0, originalBmp.height - sh)
                                val cropped = Bitmap.createBitmap(originalBmp, left, top, sw, sh)
                                val adjusted = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
                                val cm = ColorMatrix().apply { setSaturation(saturation); val m = floatArrayOf(brightness,0f,0f,0f,0f, 0f,brightness,0f,0f,0f, 0f,0f,brightness,0f,0f, 0f,0f,0f,1f,0f); postConcat(ColorMatrix(m)) }
                                AndroidCanvas(adjusted).drawBitmap(cropped, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) })
                                if (cropped !== originalBmp) cropped.recycle()
                                val f = File(context.cacheDir, "lanjing-edit-${System.currentTimeMillis()}.jpg")
                                FileOutputStream(f).use { adjusted.compress(Bitmap.CompressFormat.JPEG, 94, it) }
                                adjusted.recycle(); f
                            }
                            try { saveImage(s.context, out) } finally { out.delete() }
                            message = "编辑结果已保存"
                        } catch (e: Exception) { message = e.message ?: "保存失败" }
                        finally { busy = false }
                    }
                }) { if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("保存", color = Color.White, fontWeight = FontWeight.Bold) }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                val side = maxWidth
                Box(Modifier.width(side).aspectRatio(if(watch)396f/484f else 1f).onSizeChanged { viewportW = it.width.toFloat(); viewportH = it.height.toFloat() }.clip(RoundedCornerShape(25.dp)).background(Color(0xff1b2226))
                    .pointerInput(bmp) { detectTransformGestures { _, pan, factor, _ -> zoom = (zoom * factor).coerceIn(1f, 8f); panX += pan.x; panY += pan.y } }, contentAlignment = Alignment.Center) {
                    if (bmp != null) Image(bmp.asImageBitmap(), "裁剪预览", Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = panX; translationY = panY }, contentScale = ContentScale.Crop,
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(saturation); val a = floatArrayOf(brightness,0f,0f,0f,0f, 0f,brightness,0f,0f,0f, 0f,0f,brightness,0f,0f,0f,0f,0f,1f,0f); val b = androidx.compose.ui.graphics.ColorMatrix(a); this *= b }))
                    else CircularProgressIndicator()
                    Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(.75f), RoundedCornerShape(25.dp)))
                    Text("拖动平移 · 双指缩放", Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).background(Color.Black.copy(.58f), CircleShape).padding(horizontal = 13.dp, vertical = 6.dp), color = Color.White, fontSize = 11.sp)
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp).glass(RoundedCornerShape(26.dp)).padding(horizontal=12.dp, vertical=8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("⌚ 表盘预览", color = Color.White, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    if (bmp != null) Image(bmp.asImageBitmap(), "圆形表盘裁切预览", Modifier.size(68.dp).clip(CircleShape).graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = panX; translationY = panY }, contentScale = ContentScale.Crop)
                }
                Text("亮度  ${(brightness * 100).toInt()}%", color = Color.White.copy(.78f), fontSize = 12.sp)
                Slider(brightness, { brightness = it }, valueRange = .45f..1.55f)
                Text("饱和度  ${(saturation * 100).toInt()}%", color = Color.White.copy(.78f), fontSize = 12.sp)
                Slider(saturation, { saturation = it }, valueRange = 0f..2f)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { zoom = 1f; panX = 0f; panY = 0f; brightness = 1f; saturation = 1f }) { Icon(Icons.Rounded.RestartAlt, null); Text("重置") }
                    message?.let { Text(it, color = if (it.contains("失败") || it.contains("无法")) Color(0xffffb4ab) else Color(0xff9addd5), fontSize = 12.sp) }
                }
            }
        }
    }
}
