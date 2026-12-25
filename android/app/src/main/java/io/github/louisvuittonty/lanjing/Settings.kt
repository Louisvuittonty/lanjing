package io.github.louisvuittonty.lanjing

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable private fun Group(name:String, body:@Composable ColumnScope.()->Unit) {
    Text(name, color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(start=12.dp,top=14.dp,bottom=6.dp))
    Surface(shape=RoundedCornerShape(22.dp),color=MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(15.dp),verticalArrangement=Arrangement.spacedBy(7.dp),content=body)
    }
}
@Composable private fun OptionSwitch(name:String,checked:Boolean,change:(Boolean)->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically) { Text(name,Modifier.weight(1f)); Switch(checked,change) }
}
@Composable fun Settings(s:Store,refresh:()->Unit) {
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var disk by remember { mutableLongStateOf(-1L) }
    var dialog by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    fun runTask(task:suspend ()->String) {
        if(busy) return
        busy=true; msg=""
        scope.launch {
            try { msg=task() } catch(e:CancellationException) { throw e }
            catch(e:Exception) { msg=(e as? ApiFailure)?.reason ?: "操作失败，请检查网络或本机存储后重试" }
            finally { busy=false }
        }
    }
    fun visit(link:String) {
        runCatching { s.context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { msg="没有可用的浏览器" }
    }
    LaunchedEffect(Unit) { disk=runCatching { cacheSize(s.context) }.getOrDefault(-1L) }
    Column(Modifier.fillMaxSize()) {
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(msg.isNotEmpty()) TextButton({msg=""}) { Text(msg) }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=115.dp)) {
            Group("显示") {
                Strip(listOf("跟随系统","浅色","深色"),s.theme) { s.theme=it; s.preferences() }
                Text("默认排序")
                Strip(orders,s.defaultSort) { s.defaultSort=it; s.preferences(); refresh() }
                OptionSwitch("详情默认显示完整图片",s.fit) { s.fit=it; s.preferences() }
            }
            Group("Wallhaven  ·  "+when { s.verified->"已连接";s.saved->"已保存，需重新验证";else->"访客" }) {
                Text("访客仅浏览安全内容。密钥加密保存在本机，重启后可留空重新验证。",fontSize=14.sp)
                OutlinedTextField(text,{ text=it.take(300) },Modifier.fillMaxWidth(),enabled=!busy,singleLine=true,
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),visualTransformation=PasswordVisualTransformation(),placeholder={ Text("新的 API Key（可选）") })
                Row {
                    Button({ val input=text; text=""; s.lock(); refresh(); runTask { s.connect(input); "验证成功" } },enabled=!busy && (text.isNotBlank() || s.saved)) { Text(if(text.isBlank() && s.saved) "重新验证" else "验证并保存") }
                    if(s.saved) TextButton({ dialog="删除本机密钥" },enabled=!busy) { Text("删除密钥") }
                }
                if(s.verified) OptionSwitch("允许选择敏感和成人分级",s.enabled) { if(it) dialog="确认已成年且当地法律允许访问" else { s.enabled=false;s.reveal=false;refresh() } }
                if(s.enabled) OptionSwitch("直接显示成人缩略图",s.reveal) { s.reveal=it }
                TextButton({visit("https://wallhaven.cc/settings/api")}) { Text("前往官网获取密钥 ↗") }
            }
            Group("本机存储") {
                Text("单张原图上限 50 MiB，缓存上限 512 MiB。收藏仅在本机保存。",fontSize=14.sp)
                TextButton({ dialog="清除原图缓存" },enabled=!busy && disk>0) { Text("清除原图缓存 · "+if(disk<0) "正在读取" else "%.1f MiB".format(disk/1048576.0)) }
                TextButton({ dialog="恢复全部屏蔽壁纸" },enabled=s.blocked.isNotEmpty()) { Text("恢复屏蔽 · ${s.blocked.size} 张") }
            }
            Group("支持") {
                Text("长按桌面添加岚镜随机壁纸小组件，点刷新图标换图。")
                TextButton({ runTask { val page=wallPage(Options(),1,null,null); "公共图库正常 · ${page.rows.size} 张" } },enabled=!busy) { Text("测试公共图库连接") }
                TextButton({visit("https://github.com/Louisvuittonty/lanjing/issues/new")}) { Text("反馈问题 ↗") }
                Text("岚镜 1.0.0 (1) · 非官方 Wallhaven 客户端，作品归原作者所有。",fontSize=13.sp)
            }
        }
    }
    if(dialog.isNotEmpty()) AlertDialog(onDismissRequest={dialog=""},title={Text(dialog+"？")},
        dismissButton={TextButton({dialog=""}) { Text("取消") }},confirmButton={TextButton({
            when(dialog) {
                "删除本机密钥" -> { s.lock(); refresh(); runTask { s.forget(); "已删除本机密钥" } }
                "清除原图缓存" -> runTask { clearCache(s.context); disk=cacheSize(s.context); "已清除原图缓存" }
                "恢复全部屏蔽壁纸" -> s.restore()
                else -> s.enabled=true
            };dialog=""
        }) { Text("确认") }})
}
