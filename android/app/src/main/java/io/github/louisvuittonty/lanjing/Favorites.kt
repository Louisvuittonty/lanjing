package io.github.louisvuittonty.lanjing

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable fun Favorites(s:Store,open:(Wall)->Unit) {
    var query by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var dialog by remember { mutableIntStateOf(0) }
    var progress by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope=rememberCoroutineScope()
    val visible=s.favorites.filter { s.visible(it) && (query.isBlank() || it.id.contains(query,true) ||
        it.json.optString("tags").contains(query,true) || it.json.optString("resolution").contains(query,true)) }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Round(Icons.Rounded.CloudOff,"收藏本机说明和屏蔽设置"){dialog=1}
        Column(Modifier.weight(1f).clickable(onClickLabel="收藏内搜索"){draft=query;dialog=2},horizontalAlignment=Alignment.CenterHorizontally) {
            Text("收藏",fontSize=18.sp,fontWeight=FontWeight.Bold)
            Text("${query.take(12)} (${visible.size})",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Round(Icons.Rounded.SaveAlt,"保存收藏到图片目录",enabled=visible.isNotEmpty() && job==null){dialog=3}
    }
    if(progress.isNotBlank()) TextButton({job?.cancel();progress=""}) { Text(progress+if(job==null) " · 关闭" else " · 取消") }
    key(query){Gallery(visible,null,{},{open(it)},s)}
    if(dialog!=0) AlertDialog(onDismissRequest={dialog=0},title={Text(when(dialog){1->"本机屏蔽（${s.blocked.size}）";2->"收藏内搜索";else->"保存 ${visible.size} 张可见收藏？"})},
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
