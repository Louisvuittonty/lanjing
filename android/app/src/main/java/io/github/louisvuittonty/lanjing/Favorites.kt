package io.github.louisvuittonty.lanjing

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable fun Favorites(s:Store,menuInsets:WindowInsets,dockInsets:WindowInsets,hasDock:Boolean,open:(Wall)->Unit) {
    var query by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var dialog by remember { mutableIntStateOf(0) }
    var progress by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope=rememberCoroutineScope()
    val visible=s.favorites.filter { s.visible(it) && (query.isBlank() || it.id.contains(query,true) ||
        it.json.optString("tags").contains(query,true) || it.json.optString("resolution").contains(query,true)) }
    // Measure both rows before laying out the first tile, including progress and large fonts.
    val horizontal=menuInsets.union(dockInsets).only(WindowInsetsSides.Horizontal)
    SubcomposeLayout(Modifier.fillMaxSize().windowInsetsPadding(horizontal).padding(horizontal=16.dp)) { bounds ->
        val top=menuInsets.getTop(this)+MenuTop.roundToPx()
        val controls=subcompose("controls") {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().heightIn(min=PageHeaderHeight),verticalAlignment=Alignment.CenterVertically) {
                    Round(Icons.Rounded.CloudOff,"收藏本机说明和屏蔽设置"){dialog=1}
                    TopTitlePill(Modifier.clickable(onClickLabel="收藏内搜索"){draft=query;dialog=2}) {
                        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                            Text("收藏",fontSize=topLabel(17.sp,18.dp),lineHeight=topLabel(20.sp,21.dp),
                                fontWeight=FontWeight.Bold,maxLines=1)
                            val secondary=MaterialTheme.typography.labelMedium.copy(
                                fontSize=topLabel(12.sp,13.dp),lineHeight=topLabel(15.sp,16.dp),
                                color=MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement=Arrangement.spacedBy(4.dp,Alignment.CenterHorizontally),
                                verticalAlignment=Alignment.CenterVertically) {
                                if(query.isNotBlank()) Text(query,Modifier.weight(1f,fill=false),style=secondary,
                                    maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("(${visible.size})",style=secondary,maxLines=1)
                            }
                        }
                    }
                    Round(Icons.Rounded.SaveAlt,"保存收藏到图片目录",enabled=visible.isNotEmpty() && job==null){dialog=3}
                }
                if(progress.isNotBlank()) TextButton({job?.cancel();progress=""},modifier=Modifier.glass(GlassCardShape)) {
                    Text(progress+if(job==null) " · 关闭" else " · 取消")
                }
            }
        }.single().measure(bounds.copy(minHeight=0,maxHeight=(bounds.maxHeight-top).coerceAtLeast(0)))
        val padding=immersiveGridPadding(menuInsets,dockInsets,this,controls.height.toDp(),hasDock)
        val grid=subcompose("grid") {
            CompositionLocalProvider(LocalGridPadding provides padding) {
                key(query){Gallery(visible,null,{},open,s)}
            }
        }.single().measure(bounds)
        layout(bounds.maxWidth,bounds.maxHeight) {
            grid.placeRelative(0,0)
            controls.placeRelative(0,top,zIndex=1f)
        }
    }
    if(dialog!=0) GlassAlertDialog(onDismissRequest={dialog=0},title={Text(when(dialog){1->"本机屏蔽（${s.blocked.size}）";2->"收藏内搜索";else->"保存 ${visible.size} 张可见收藏？"})},
        text={ Column(Modifier.verticalScroll(rememberScrollState())) {
            when(dialog) {
                1->{
                    Text("收藏仅保存在本机。恢复显示不会更改内容授权。")
                    s.blocked.forEach { id -> TextButton({s.unblock(id)}) { Text("恢复显示  $id") } }
                }
                2->{
                    OutlinedTextField(draft,{draft=it.take(120)},label={Text("编号、分辨率或已存标签")},singleLine=true)
                    TextButton({query="";dialog=0}) { Text("清除筛选") }
                }
                else->Text("逐张保存原图，会消耗流量和存储空间。")
            }
        }},dismissButton={if(dialog!=1)TextButton({dialog=0}){Text("取消")}},confirmButton={TextButton({
            if(dialog==2) query=draft.trim()
            if(dialog==3) job=scope.launch {
                var done=0
                try {
                    visible.forEachIndexed { index,w ->
                        ensureActive(); progress="正在保存 ${index+1}/${visible.size}"
                        try {
                            if(s.visible(w)) {
                                val file=original(s.context,w)
                                if(s.visible(w)) {saveImage(s.context,file);done++}
                            }
                        } catch(e:CancellationException){throw e} catch(_:Exception){ /* count failed entries below */ }
                    }
                    progress="已保存 $done 张，跳过或失败 ${visible.size-done} 张"
                } finally { job=null }
            }
            dialog=0
        }) {Text(when(dialog){1->"完成";2->"搜索";else->"保存"})}})
}
