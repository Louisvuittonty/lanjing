package io.github.louisvuittonty.lanjing

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.layer.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val backdropPhoto=compositionLocalOf<GraphicsLayer?> { null }
@Composable private fun Modifier.frost()=lens(backdropPhoto.current,Offset.Zero)
@Composable private fun Action(icon:ImageVector,label:String,enabled:Boolean=true,tint:Color=Color.White,click:()->Unit) {
    val src=remember { MutableInteractionSource() }
    Box(Modifier.size(48.dp).pressBounce(src).clip(CircleShape).clickable(src,null,enabled,role=Role.Button,onClick=click),contentAlignment=Alignment.Center) {
        Icon(icon,label,Modifier.size(24.dp),if(enabled)tint else tint.copy(.42f))
    }
}

@Composable fun Detail(w:Wall,s:Store,close:()->Unit,search:(String)->Unit,toSearch:(()->Unit)?) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var current by remember { mutableStateOf(w) }
    var chrome by remember { mutableStateOf(true) }
    var panel by remember { mutableStateOf("") }
    var editor by remember { mutableStateOf(false) }
    var watch by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf("") }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var turns by remember { mutableIntStateOf(0) }
    var fit by remember { mutableStateOf(s.fit) }
    var saving by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<File?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val related=remember { Feed(Options(q="like:${w.id}",sort=4,rating=bitFor(w.purity))) }
    var nested by remember { mutableStateOf<Wall?>(null) }
    fun reset(){ zoom=1f;pan=Offset.Zero }
    fun similar(){
        panel="相似壁纸"
        if(related.rows.isEmpty() && !related.busy) related.reload(scope,s)
    }
    fun message(msg:String)=Toast.makeText(context,msg,Toast.LENGTH_SHORT).show()
    val link="https://wallhaven.cc/w/${w.id}"
    fun send(intent:Intent) { runCatching { context.startActivity(intent) }.onFailure { message("没有可用的应用") } }
    fun save(){
        if(saving)return
        saving=true
        scope.launch {
            try {
                val file=original(s.context,w)
                if(s.visible(w)) {saveImage(s.context,file);message("已保存到图片目录")}
            } catch(e:CancellationException){ throw e } catch(_:Exception){message("保存失败，请检查存储和网络")}
            finally {saving=false}
        }
    }
    BackHandler { when { editor -> editor=false; panel!=""->panel="";!chrome->chrome=true;else->close() } }
    LaunchedEffect(attempt) {
        loading=true;error=false
        try { current=fetchDetail(w,s.access()) }
        catch(e:CancellationException){throw e}
        catch(e:Exception){error=true; if(e is ApiFailure && e.reason=="密钥未获授权" && w.purity!="sfw") s.lock()}
        finally {loading=false}
    }
    LaunchedEffect(w.path,attempt) {
        failed=false
        try { photo=original(s.context,w) }
        catch(e:CancellationException){throw e} catch(_:Exception){failed=true}
    }
    if(editor){ Editor(current,s,watch){editor=false};return }
    if(panel=="相似壁纸") {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(safeChrome()).padding(horizontal=16.dp)) {
            PageHeader(panel,{panel=""});FeedGrid(related,s){nested=it}
        }
        nested?.takeIf { s.visible(it) }?.let { item->key(item.id){Detail(item,s,{nested=null},search,toSearch)} }
        return
    }
    val layer=if(Build.VERSION.SDK_INT>=31) rememberGraphicsLayer() else null
    val capture=if(layer==null)Modifier else Modifier.drawWithContent {
        layer.record { this@drawWithContent.drawContent() };drawLayer(layer)
    }
    val favorite=s.favorites.any { it.id==w.id }
    MaterialTheme(colorScheme=glassScheme(true)) {
        CompositionLocalProvider(backdropPhoto provides layer,LocalContentColor provides Color.White) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Box(Modifier.fillMaxSize().then(capture).clipToBounds().background(Color.Black)
                    .semantics { onClick("切换控件显示"){chrome=!chrome;true} }
                    .pointerInput(Unit) {
                        detectTapGestures(onTap={chrome=!chrome},onDoubleTap={pt ->
                            if(zoom>1f)reset() else { zoom=2f;pan=Offset(size.width/2f,size.height/2f)-pt }
                        })
                    }.pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed=false)
                            var travel=Offset.Zero;var pinch=false
                            do {
                                val event=awaitPointerEvent()
                                val delta=event.calculatePan()
                                if(event.changes.size>1) pinch=true
                                travel+=delta
                                if(pinch || travel.getDistance()>viewConfiguration.touchSlop) {
                                    event.changes.forEach { it.consume() }
                                    zoom=(zoom*event.calculateZoom()).coerceIn(1f,6f)
                                    if(zoom>1f) {
                                        val dx=size.width*(zoom-1f)/2;val dy=size.height*(zoom-1f)/2
                                        pan=Offset((pan.x+delta.x).coerceIn(-dx,dx),(pan.y+delta.y).coerceIn(-dy,dy))
                                    } else pan=Offset.Zero
                                }
                            } while(event.changes.any { it.pressed })
                            if(!pinch && zoom==1f && travel.y < -72.dp.toPx() && -travel.y>kotlin.math.abs(travel.x)*1.4f) similar()
                        }
                    }) {
                    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                        val odd=turns%2==1
                        AsyncImage(photo ?: w.thumb,"壁纸 ${w.id}",Modifier.requiredSize(if(odd)maxHeight else maxWidth,if(odd)maxWidth else maxHeight)
                            .graphicsLayer {rotationZ=90f*turns;scaleX=zoom;scaleY=zoom;translationX=pan.x;translationY=pan.y},
                            contentScale=if(fit)ContentScale.Fit else ContentScale.Crop)
                    }
                }
                if(photo==null) {
                    if(failed)SoftButton("重试载入原图",Modifier.align(Alignment.Center)){attempt++}
                    else CircularProgressIndicator(Modifier.align(Alignment.Center),color=Color.White)
                }
                androidx.compose.animation.AnimatedVisibility(chrome,enter=fadeIn(),exit=fadeOut()) {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(.48f),.18f to Color.Transparent,.8f to Color.Transparent,1f to Color.Black.copy(.39f)))
                        .windowInsetsPadding(safeChrome()).padding(horizontal=13.dp,vertical=8.dp)) {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.frost()){Action(Icons.Rounded.ChevronLeft,"返回",click=close)}
                            if(toSearch!=null) Box(Modifier.frost()){Action(Icons.Rounded.KeyboardDoubleArrowLeft,"直接返回搜索页",click=toSearch)}
                            Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                                Column(Modifier.frost().padding(horizontal=13.dp,vertical=5.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                    Text(current.json.optString("resolution"),fontSize=14.sp,lineHeight=19.sp,maxLines=1,fontWeight=FontWeight.SemiBold)
                                    val bytes=current.json.optLong("file_size")
                                    Text(if(bytes>0) "%.2f MB".format(bytes/1048576.0) else "大小未知",fontSize=11.sp,lineHeight=16.sp,maxLines=1)
                                }
                            }
                            Row(Modifier.frost()) {
                                Action(Icons.Rounded.Info,"壁纸信息"){panel="壁纸信息"}
                                Action(Icons.Rounded.MoreHoriz,"更多操作"){panel="更多操作"}
                            }
                        }
                        if(photo!=null) Column(Modifier.align(Alignment.BottomStart),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.frost()){Action(Icons.Rounded.Watch,"表盘预览"){panel="表盘"}}
                            Column(Modifier.frost()) {
                                Action(if(fit) Icons.Rounded.OpenInFull else Icons.Rounded.CloseFullscreen,"切换预览构图"){fit=!fit;reset()}
                                Action(Icons.Rounded.RotateRight,"旋转"){turns=(turns+1)%4;reset()}
                            }
                        }
                        Box(Modifier.align(Alignment.BottomCenter).frost()) { Action(Icons.Rounded.KeyboardArrowUp,"上滑查看相似壁纸",click=::similar) }
                        Column(Modifier.align(Alignment.BottomEnd),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                            if(photo!=null) Box(Modifier.frost()){Action(Icons.Rounded.Tune,"编辑"){watch=false;editor=true}}
                            Column(Modifier.frost()) {
                                Action(Icons.Rounded.SaveAlt,if(saving)"保存中" else "保存原图",!saving,click=::save)
                                Action(if(favorite)Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,if(favorite)"取消收藏" else "收藏",
                                    tint=if(favorite)Color(0xffff4276) else Color.White){s.toggle(current)}
                            }
                        }
                    }
                }
                if(panel=="表盘") WatchSheet(photo,{panel=""}) {panel="";watch=true;editor=true}
                if(panel=="更多操作" || panel=="壁纸信息") {
                    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() },null){panel=""}
                        .windowInsetsPadding(safeChrome()).padding(top=66.dp,start=14.dp,end=14.dp,bottom=12.dp)) {
                        Column(Modifier.align(Alignment.TopEnd).widthIn(max=310.dp).glass(RoundedCornerShape(26.dp))
                            .verticalScroll(rememberScrollState()).padding(15.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            if(panel=="壁纸信息") {
                                Text("类型  ·  ${current.json.optString("category")}   ${w.purity.uppercase()}   #${w.id}",fontWeight=FontWeight.Bold)
                                if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
                                if(error)TextButton({attempt++}){Text("重试获取详情")}
                                val name=current.json.optJSONObject("uploader")?.optString("username")?.takeIf { it.isNotBlank() && it!="null" }
                                if(name!=null)TextButton({search("@${name}")}){Text("上传者：$name")}
                                Text("颜色")
                                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                    paletteFrom(current.json).forEach { color ->
                                        val hex="%06x".format(color.toArgb() and 0xffffff)
                                        Box(Modifier.size(36.dp).clip(CircleShape).background(color).clickable(onClickLabel="颜色 #$hex"){
                                            send(Intent(Intent.ACTION_VIEW,Uri.parse("https://wallhaven.cc/search?colors=$hex")))
                                        }.semantics { contentDescription="颜色 #$hex" })
                                    }
                                }
                                Text("标签")
                                val tags=tagsFrom(current.json)
                                if(tags.isEmpty() && !loading)Text("暂无标签",color=Color.LightGray)
                                tags.forEach { tag -> Text(tag,Modifier.fillMaxWidth().clickable { search(tag) }.padding(vertical=10.dp),color=MaterialTheme.colorScheme.primary) }
                            } else {
                                Setting(Icons.Rounded.Flag,"举报"){confirm="举报"}
                                Setting(Icons.Rounded.VisibilityOff,"屏蔽",danger=true){confirm="屏蔽"}
                                Setting(Icons.Rounded.Share,"分享原站链接"){
                                    send(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,link),"分享原站链接"))
                                }
                                Setting(Icons.Rounded.OpenInNew,"在 Wallhaven 查看"){send(Intent(Intent.ACTION_VIEW,Uri.parse(link)))}
                            }
                        }
                    }
                }
                if(confirm!="") AlertDialog(onDismissRequest={confirm=""},title={Text("$confirm？")},
                    text={Text(if(confirm=="屏蔽")"隐藏编号 ${w.id}，可在收藏的本机说明恢复。" else "将打开官方页面，请自行决定是否举报，岚镜不会代为发送。")},
                    dismissButton={TextButton({confirm=""}){Text("取消")}},confirmButton={TextButton({
                        if(confirm=="屏蔽"){s.block(w.id);close()}else send(Intent(Intent.ACTION_VIEW,Uri.parse(link)))
                        confirm=""
                    }){Text(if(confirm=="屏蔽")confirm else "前往官方页面")}})
            }
        }
    }
}

@Composable fun safeChrome()=WindowInsets.safeDrawing.union(WindowInsets.mandatorySystemGestures).union(WindowInsets.navigationBars).union(WindowInsets.displayCutout)

@Composable fun ClockPreview(modifier:Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit){while(true){delay(15000);now=System.currentTimeMillis()}}
    Text(android.text.format.DateFormat.format("HH:mm",now).toString(),modifier.padding(16.dp),fontWeight=FontWeight.Bold,color=Color.White,
        style=MaterialTheme.typography.headlineLarge.copy(shadow=Shadow(Color.Black,Offset(1f,2f),7f)),maxLines=1)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun WatchSheet(file:File?,close:()->Unit,edit:()->Unit) {
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal=20.dp,vertical=12.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Round(Icons.Rounded.Close,"关闭",click=close)
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {Text("表盘",fontWeight=FontWeight.Bold);Text("预览",fontSize=13.sp)}
                Spacer(Modifier.size(46.dp))
            }
            val shape=RoundedCornerShape(22)
            Box(Modifier.widthIn(max=238.dp).fillMaxWidth().aspectRatio(396f/484f).shadow(12.dp,shape).border(3.dp,Color.Gray,shape).padding(3.dp).clip(shape).border(10.dp,Color.Black,shape)) {
                AsyncImage(file,"表盘预览",Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                ClockPreview(Modifier.align(Alignment.BottomEnd))
            }
            Text("时钟与边框仅供预览，保存后请在手表配套应用中选用图片。",fontSize=14.sp)
            SoftButton("编辑表盘图片",Modifier.fillMaxWidth(),primary=true,click=edit)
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
