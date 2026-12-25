package io.github.louisvuittonty.lanjing

import android.content.Intent
import android.widget.Toast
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@Composable
fun Detail(w: Wall, s: Store, close: () -> Unit, search: (String) -> Unit) {
    var current by remember(w.id) { mutableStateOf(w) }
    var chrome by remember { mutableStateOf(true) }
    var editor by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmBlock by remember { mutableStateOf(false) }
    var zoom by remember(w.id) { mutableFloatStateOf(1f) }
    var panX by remember(w.id) { mutableFloatStateOf(0f) }
    var panY by remember(w.id) { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    BackHandler { if (editor) editor = false else close() }

    LaunchedEffect(w.id) {
        loading = true
        try { current = fetchDetail(w, s.access()); error = null }
        catch (e: Exception) { error = e.message ?: "详情加载失败" }
        finally { loading = false }
    }

    var photo by remember(w.path) { mutableStateOf<File?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(w.path,attempt) {
        failed=false
        try { photo=original(s.context,w) } catch(_:Exception) { failed=true }
    }
    if(editor) { Editor(current,s) { editor=false }; return }
    Box(Modifier.fillMaxSize().background(Color(0xff080b0d)).clickable { chrome = !chrome }) {
        AsyncImage(model = photo ?: current.thumb, contentDescription = "壁纸详情", contentScale = if (s.fit) ContentScale.Fit else ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = panX; translationY = panY }
                .pointerInput(current.id) { detectTransformGestures { centroid, pan, gestureZoom, _ ->
                    zoom = (zoom * gestureZoom).coerceIn(1f, 5f); panX += pan.x; panY += pan.y
                } }.clickable { chrome = !chrome })
        if (chrome) {
            Box(Modifier.fillMaxWidth().statusBarsPadding().padding(14.dp)) {
                IconButton(onClick = close, modifier = Modifier.align(Alignment.CenterStart).background(Color.Black.copy(.42f), CircleShape)) {
                    Icon(Icons.Rounded.ArrowBack, "返回", tint = Color.White)
                }
                Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = { scope.launch { try { val f = original(s.context, current); val uri = saveImage(s.context, f); Toast.makeText(context, "已保存到图片目录", Toast.LENGTH_SHORT).show() } catch (e: Exception) { Toast.makeText(context, e.message ?: "保存失败", Toast.LENGTH_LONG).show() } } }, modifier = Modifier.background(Color.Black.copy(.42f), CircleShape)) { Icon(Icons.Rounded.Download, "保存", tint = Color.White) }
                    IconButton(onClick = { editor = true }, modifier = Modifier.background(Color.Black.copy(.42f), CircleShape)) { Icon(Icons.Rounded.Crop, "裁剪编辑", tint = Color.White) }
                    IconButton(onClick = { val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "https://wallhaven.cc/w/${current.id}"); context.startActivity(Intent.createChooser(intent, "分享壁纸链接")) }, modifier = Modifier.background(Color.Black.copy(.42f), CircleShape)) { Icon(Icons.Rounded.Share, "分享", tint = Color.White) }
                }
            }
            Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding(), color = Color.Black.copy(.72f), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("岚镜 · 壁纸详情", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                            Text("${current.id}  ·  ${current.purity}", color = Color.White.copy(.67f), fontSize = 12.sp)
                        }
                        IconButton(onClick = { s.toggle(current) }) { Icon(if (s.favorites.any { it.id == current.id }) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "收藏", tint = Color(0xffff778b)) }
                        IconButton(onClick = { confirmBlock = true }) { Icon(Icons.Rounded.Block, "屏蔽", tint = Color.White) }
                    }
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    error?.let { Text(it, color = Color(0xffffb4ab), fontSize = 12.sp) }
                    val tags = tagsFrom(current.json)
                    if (tags.isNotEmpty()) {
                        Text("标签", color = Color.White.copy(.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            tags.forEach { tag -> SuggestionChip(onClick = { search(tag) }, label = { Text(tag, color = Color.White) }, colors = SuggestionChipDefaults.suggestionChipColors(containerColor = Color.White.copy(.13f))) }
                        }
                    }
                    val colors = paletteFrom(current.json)
                    if (colors.isNotEmpty()) {
                        Text("色彩", color = Color.White.copy(.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp, bottom = 7.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { colors.forEach { Box(Modifier.size(26.dp).clip(CircleShape).background(it)) } }
                    }
                    val author = current.json.optJSONObject("uploader")?.optString("username")?.takeIf { it.isNotBlank() && it != "null" }
                    Text("上传者：${author ?: "未知"}     ${current.json.optString("resolution")}", color = Color.White.copy(.8f), fontSize = 13.sp, modifier = Modifier.padding(top = 11.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { search("like:${current.id}") }, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text("相似壁纸") }
                        OutlinedButton(onClick = { zoom = 1f; panX = 0f; panY = 0f; chrome = false }) { Icon(Icons.Rounded.Fullscreen, "沉浸查看") }
                    }
                }
            }
        }
        if (confirmBlock) AlertDialog(onDismissRequest = { confirmBlock = false }, title = { Text("屏蔽这张壁纸？") }, text = { Text("它将从首页、搜索和收藏展示中隐藏。") }, confirmButton = { TextButton(onClick = { s.block(current.id); confirmBlock = false; close() }) { Text("屏蔽") } }, dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text("取消") } })
        if(photo==null) {
            if(failed) Button({ attempt++ },Modifier.align(Alignment.Center)) { Text("原图加载失败 · 重试") }
            else CircularProgressIndicator(Modifier.align(Alignment.Center),color=Color.White)
        }
    }
}

private fun tagsFrom(json: JSONObject): List<String> {
    val a = json.optJSONArray("tags") ?: JSONArray()
    return (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() && it != "null" } }.distinct().take(30)
}
private fun paletteFrom(json: JSONObject): List<Color> {
    val a = json.optJSONArray("colors") ?: return emptyList()
    return (0 until a.length()).mapNotNull { i -> try { Color(android.graphics.Color.parseColor(a.optString(i))) } catch (_: Exception) { null } }.take(8)
}
