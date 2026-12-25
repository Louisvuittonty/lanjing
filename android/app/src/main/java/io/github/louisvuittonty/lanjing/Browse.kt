package io.github.louisvuittonty.lanjing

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException

private val topics=linkedMapOf("太空" to "space","森林" to "forest","山峦" to "mountain","海洋" to "ocean","城市风光" to "cityscape","摄影" to "photography","抽象" to "abstract","科幻" to "science fiction","水下世界" to "underwater","表盘" to "watch face")

@Composable fun Thumb(w:Wall,s:Store) {
    var failed by remember(w.thumb) { mutableStateOf(false) }
    when {
        w.purity=="nsfw" && !s.reveal -> Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) { Text("成人内容 · 点按查看") }
        else -> {
            AsyncImage(model=w.thumb,contentDescription=w.json.optString("resolution"),modifier=Modifier.fillMaxSize(),
                contentScale=ContentScale.Crop,onError={failed=true},onSuccess={failed=false})
            if(failed) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) { Text("预览不可用",fontSize=12.sp) }
        }
    }
}

@Composable fun Discover(s:Store,search:(String)->Unit) {
    LazyColumn(contentPadding=PaddingValues(bottom=LocalListEnd.current),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        items(topics.entries.toList(),key={it.key}) { (title,query) ->
            var retry by remember { mutableIntStateOf(0) }
            var failed by remember { mutableStateOf(false) }
            val cards=s.shelves[query]?.filter { s.visible(it) }
            LaunchedEffect(query,retry) {
                if(s.shelves[query]!=null) return@LaunchedEffect
                failed=false
                try { s.shelves[query]=wallPage(Options(sort=4,q=query),1,null,null).rows.take(9) }
                catch(e:CancellationException) { throw e } catch(_:Exception) { failed=true }
            }
            Column {
                Row(Modifier.fillMaxWidth().clickable { search(query) }.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(title,Modifier.weight(1f),fontSize=21.sp,fontWeight=FontWeight.Bold)
                    Text("查看全部  ›",color=MaterialTheme.colorScheme.primary,fontSize=14.sp)
                }
                if(failed) TextButton({retry++}) { Text("加载失败 · 重试") }
                else LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    items(cards?.size ?: 3) { i ->
                        Box(Modifier.size(132.dp,202.dp).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { search(query) }) {
                            cards?.get(i)?.let { Thumb(it,s) }
                        }
                    }
                }
            }
        }
    }
}

@Composable fun SearchBox(q:String,change:(String)->Unit,s:Store,search:(String)->Unit,clear:()->Unit) {
    val focus=LocalFocusManager.current
    fun go(term:String) { focus.clearFocus(); search(term) }
    OutlinedTextField(q,{change(it.take(180))},Modifier.fillMaxWidth().padding(vertical=9.dp).glass(RoundedCornerShape(22.dp)),singleLine=true,shape=RoundedCornerShape(22.dp),colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=Color.Transparent,unfocusedBorderColor=Color.Transparent,focusedContainerColor=MaterialTheme.colorScheme.surface,unfocusedContainerColor=MaterialTheme.colorScheme.surface),
        placeholder={ Text("搜索壁纸、标签或作者") },
        leadingIcon={IconButton({go(q)}) { Icon(Icons.Rounded.Search,"搜索壁纸") }},
        trailingIcon={if(q.isNotEmpty()) IconButton(clear) { Icon(Icons.Rounded.Close,"清空") }},
        keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={go(q)}))
    if(q.isEmpty()) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=114.dp)) {
            Text("探索主题",fontWeight=FontWeight.Bold,modifier=Modifier.padding(vertical=10.dp))
            Strip(topics.keys.toList(),-1) { go(topics.values.elementAt(it)) }
            if(s.history.isNotEmpty()) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("最近搜索",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                    TextButton({s.record("")}) { Text("清除记录") }
                }
                s.history.forEach { Text(it,Modifier.fillMaxWidth().clickable { go(it) }.padding(vertical=13.dp)) }
            }
        }
    }
}

@Composable private fun Bits(labels:List<String>,value:Int,set:(Int)->Unit) {
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i,label ->
            val bit=4 shr i
            SoftButton(label,primary=(bit and value)!=0){set(flip(value,bit))}
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Filters(initial:Options,s:Store,dismiss:()->Unit,apply:(Options)->Unit) {
    var opt by remember { mutableStateOf(if(s.access()==null) initial.copy(rating=4) else initial) }
    ModalBottomSheet(onDismissRequest=dismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            Text("筛选壁纸",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            Text("类别 · 可多选")
            Bits(listOf("综合","动漫","人物"),opt.category) { opt=opt.copy(category=it) }
            Text("画面比例")
            Strip(listOf("不限","纵向","横向","1:1","21:9"),opt.ratio) { opt=opt.copy(ratio=it) }
            Text("最低分辨率")
            Strip(listOf("不限","1920×1080","1080×1920","4K"),opt.minimum) { opt=opt.copy(minimum=it) }
            if(opt.sort!=0) Strip(listOf("降序","升序"),if(opt.asc) 1 else 0) { opt=opt.copy(asc=it==1) }
            if(s.access()!=null) Bits(listOf("安全","敏感","成人"),opt.rating) { opt=opt.copy(rating=it) }
            else Text("仅安全内容 · 可在设置中管理分级",fontSize=13.sp)
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                SoftButton("重置"){ opt=Options(sort=initial.sort,q=initial.q) }
                SoftButton("应用筛选",Modifier.weight(1f),primary=true){ apply(opt) }
            }
        }
    }
}
