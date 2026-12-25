package io.github.louisvuittonty.lanjing

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.dismiss as dismissAction
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import kotlinx.coroutines.CancellationException

@Composable fun Thumb(w:Wall,s:Store) {
    var failed by remember(w.thumb) { mutableStateOf(false) }
    val restricted = shouldBlurThumbnail(w.purity, s.reveal)
    val cpuBlur = needsCpuPreviewBlur(restricted, Build.VERSION.SDK_INT)
    val context = LocalContext.current
    // Recreate the painter across recycled ids and policy changes; restricted content is veiled from frame one.
    key(w.id, restricted) {
        val request = remember(w.thumb, cpuBlur) {
            ImageRequest.Builder(context).data(w.thumb).allowHardware(!cpuBlur)
                .apply { if (cpuBlur) transformations(RestrictedPreviewTransformation()) }
                .build()
        }
        AsyncImage(model=request,contentDescription=w.json.optString("resolution"),
            modifier=Modifier.fillMaxSize().then(if (restricted && !cpuBlur) Modifier.blur(restrictedPreviewBlurDp().dp) else Modifier),
            contentScale=ContentScale.Crop,onError={failed=true},onSuccess={failed=false})
    }
    if (restricted) Box(Modifier.fillMaxSize().background(Color.White.copy(RestrictedPreviewVeilAlpha)))
    if(failed) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) { Text("预览不可用",fontSize=12.sp) }
}

private val suggestions=listOf("video games","black holes","fantasy art","illustration","futuristic","abstract",
    "cosplay","pixel art","sunset","nature","WLOP","cyber","earth","linux","dark")

@OptIn(ExperimentalLayoutApi::class)
@Composable fun SearchBox(q:String,change:(String)->Unit,s:Store,search:(String)->Unit,cancel:()->Unit) {
    val focus=LocalFocusManager.current
    val keyboard=LocalSoftwareKeyboardController.current
    val field=remember { FocusRequester() }
    val c=MaterialTheme.colorScheme
    fun go(term:String) {
        if(term.isNotBlank()) { keyboard?.hide(); focus.clearFocus(); search(term) }
    }
    LaunchedEffect(field) {
        field.requestFocus()
        withFrameNanos { }
        keyboard?.show()
    }
    val bottomInsets=WindowInsets.ime.union(WindowInsets.navigationBars).union(WindowInsets.mandatorySystemGestures)
    Column(Modifier.fillMaxSize().windowInsetsPadding(bottomInsets.only(WindowInsetsSides.Bottom))) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            if(s.history.isNotEmpty()) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("最近搜索",Modifier.weight(1f),fontSize=22.sp,fontWeight=FontWeight.Bold)
                    TextButton({s.record("")}) { Text("全部清除") }
                }
                Column(Modifier.glass(RoundedCornerShape(22.dp))) {
                    s.history.take(12).forEach { term ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).clickable { go(term) }.padding(13.dp),verticalAlignment=Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Search,null,tint=c.onSurfaceVariant)
                                Text("  $term",maxLines=2)
                            }
                            IconButton({s.removeQuery(term)}) { Icon(Icons.Rounded.DeleteOutline,"删除搜索记录：$term",tint=c.onSurfaceVariant) }
                        }
                    }
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("热门搜索",Modifier.weight(1f),fontSize=22.sp,fontWeight=FontWeight.Bold)
                Text("参考词",color=c.onSurfaceVariant,fontSize=13.sp)
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                suggestions.forEach { term -> Text(term,Modifier.glass().clickable { go(term) }.padding(horizontal=14.dp,vertical=10.dp),fontWeight=FontWeight.Medium,fontSize=14.sp) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically) {
            Row(Modifier.weight(1f).heightIn(min=52.dp).glass(),verticalAlignment=Alignment.CenterVertically) {
                IconButton({ if(q.isBlank()) { field.requestFocus(); keyboard?.show() } else go(q) }) { Icon(Icons.Rounded.Search,"搜索") }
                BasicTextField(q,{change(it.take(180))},Modifier.weight(1f).focusRequester(field).semantics { contentDescription="搜索关键词" },singleLine=true,
                    textStyle=MaterialTheme.typography.bodyLarge.copy(color=c.onSurface),cursorBrush=SolidColor(c.primary),
                    keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={go(q)}),
                    decorationBox={inner->Box { if(q.isEmpty()) Text("搜索",color=c.onSurfaceVariant);inner() }})
                if(q.isNotEmpty()) IconButton({change("");field.requestFocus()}) { Icon(Icons.Rounded.Cancel,"清除关键词",tint=c.onSurfaceVariant) }
            }
            Round(Icons.Rounded.Close,"取消搜索，返回原标签") { keyboard?.hide();focus.clearFocus();cancel() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Filters(initial:Options,isSearch:Boolean,dismiss:()->Unit,apply:(Options)->Unit) {
    var opt by remember { mutableStateOf(initial) }
    val c=MaterialTheme.colorScheme
    val sheet=rememberModalBottomSheetState(skipPartiallyExpanded=true)
    val scope=rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest=dismiss,sheetState=sheet,containerColor=Color.Transparent,
        contentColor=c.onSurface,tonalElevation=0.dp,shape=GlassCardShape,
        dragHandle=null,contentWindowInsets={WindowInsets(0,0,0,0)}) {
        // Draw inside the draggable surface so the gradient moves with the handle and sheet.
        Column(Modifier.fillMaxWidth().glassBackground().windowInsetsPadding(BottomSheetDefaults.windowInsets)
            .padding(horizontal=18.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).semantics(mergeDescendants=true) {
                dismissAction("关闭筛选") {
                    scope.launch { sheet.hide(); if(!sheet.isVisible) dismiss() }
                    true
                }
            }) { BottomSheetDefaults.DragHandle() }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Round(Icons.Rounded.Close,"取消筛选",click=dismiss)
                Text("筛选",Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center,fontWeight=FontWeight.Bold,fontSize=18.sp)
                Round(Icons.Rounded.Check,"应用筛选",accent=true){apply(opt)}
            }
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(vertical=18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("方向",fontWeight=FontWeight.SemiBold)
                Strip(listOf("不限","纵向","横向","方形 · 1:1","21:9"),opt.ratio){opt=opt.copy(ratio=it)}
                Text("类型",fontWeight=FontWeight.SemiBold)
                Column(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=3.dp)) {
                    listOf("综合","动漫","人物").forEachIndexed { i,label ->
                        val bit=4 shr i
                        ToggleRow(label,opt.category and bit!=0) {opt=opt.copy(category=flip(opt.category,bit))}
                    }
                }
                Text("最低分辨率",fontWeight=FontWeight.SemiBold)
                Strip(listOf("不限","1920×1080","1080×1920","4K"),opt.minimum){opt=opt.copy(minimum=it)}
                if(isSearch) Strip(orders.mapIndexed { i,v-> if(i==3) "$v · ${periods[opt.period]}" else v },opt.sort,
                    period=opt.period,changePeriod={opt=opt.copy(period=it)}){opt=opt.copy(sort=it)}
                if(opt.sort!=0) Strip(listOf("降序","升序"),if(opt.asc)1 else 0){opt=opt.copy(asc=it==1)}
                TextButton({ opt=Options(sort=initial.sort,q=initial.q,rating=initial.rating,period=initial.period) }) { Text("重置方向与类型等筛选") }
            }
        }
    }
}
