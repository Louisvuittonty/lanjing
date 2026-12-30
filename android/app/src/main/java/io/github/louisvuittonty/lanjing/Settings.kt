package io.github.louisvuittonty.lanjing

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable fun Inset(body:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(23.dp)).background(MaterialTheme.colorScheme.surface).padding(horizontal=15.dp,vertical=3.dp),content=body)
}
@Composable fun ToggleRow(name:String,checked:Boolean,change:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=50.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(name,Modifier.weight(1f))
        Switch(checked,change,modifier=Modifier.semantics { contentDescription=name },colors=SwitchDefaults.colors(checkedTrackColor=Color(0xff34c759),checkedThumbColor=Color.White))
    }
}
@Composable fun Setting(icon:ImageVector,name:String,value:String="",danger:Boolean=false,enabled:Boolean=true,action:()->Unit) {
    val c=MaterialTheme.colorScheme
    val ink=when { !enabled->c.onSurfaceVariant.copy(.5f);danger->c.error;else->c.onSurface }
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).clickable(enabled=enabled,role=Role.Button,onClick=action),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Icon(icon,null,Modifier.size(22.dp),if(danger || !enabled) ink else c.primary)
        Text(name,Modifier.weight(1f),color=ink)
        if(value.isNotBlank()) Text(value,color=c.onSurfaceVariant,fontSize=14.sp)
        Icon(Icons.Rounded.ChevronRight,null,Modifier.size(18.dp),c.onSurfaceVariant.copy(.6f))
    }
}
@Composable private fun Picker(icon:ImageVector,name:String,values:List<String>,current:Int,set:(Int)->Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Setting(icon,name,values[current]){menu=true}
        ChoiceMenu(menu,{menu=false},values,current,set)
    }
}
@Composable private fun Line()=HorizontalDivider(Modifier.padding(start=32.dp),thickness=.5.dp,color=MaterialTheme.colorScheme.outlineVariant)
@Composable private fun Note(value:String)=Text(value,Modifier.padding(horizontal=10.dp),fontSize=13.sp,lineHeight=19.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)

@Composable fun Settings(s:Store,account:Boolean,navigate:()->Unit,refresh:()->Unit) {
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var disk by remember { mutableLongStateOf(-1L) }
    var dialog by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    val c=MaterialTheme.colorScheme
    val status=when { s.verified->"已连接";s.saved->"待验证";else->"访客" }
    fun task(block:suspend ()->String) {
        if(busy) return
        busy=true; msg=""
        scope.launch {
            try { msg=block() } catch(e:CancellationException) { throw e }
            catch(e:Exception) { msg=(e as? ApiFailure)?.reason ?: "操作失败，请检查网络或本机存储后重试" }
            finally { busy=false }
        }
    }
    fun launch(intent:Intent) {
        runCatching { s.context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { msg="没有可用的应用" }
    }
    fun visit(link:String)=launch(Intent(Intent.ACTION_VIEW,Uri.parse(link)))
    fun verify(raw:String) {
        text=""; s.lock(); refresh()
        task { s.connect(raw); "验证成功，默认为安全内容" }
    }
    LaunchedEffect(Unit) { disk=runCatching { cacheSize(s.context) }.getOrDefault(-1L) }
    if(account) PageHeader("Wallhaven",navigate)
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(msg.isNotEmpty()) TextButton({msg=""}) { Text(msg,Modifier.semantics { liveRegion=LiveRegionMode.Polite }) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(top=12.dp,bottom=LocalListEnd.current),verticalArrangement=Arrangement.spacedBy(17.dp)) {
        if(account) {
            Note("API Key  ·  $status")
            Inset {
                BasicTextField(text,{text=it.take(300)},Modifier.fillMaxWidth().padding(vertical=16.dp).semantics { contentDescription="新的 Wallhaven API Key" },
                    singleLine=true,enabled=!busy,textStyle=MaterialTheme.typography.bodyLarge.copy(color=c.onSurface),
                    cursorBrush=androidx.compose.ui.graphics.SolidColor(c.primary),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),
                    visualTransformation=PasswordVisualTransformation(),decorationBox={inner->Box { if(text.isEmpty()) Text("新的 API Key",color=c.onSurfaceVariant);inner() }})
                HorizontalDivider()
                Setting(Icons.Rounded.Key,if(s.saved)"替换并验证密钥" else "保存并验证密钥",enabled=!busy && text.isNotBlank()){verify(text)}
                if(s.saved) {
                    Line();Setting(Icons.Rounded.Language,"测试连接并验证密钥",enabled=!busy){verify("")}
                    Line();Setting(Icons.Rounded.DeleteOutline,"删除本机 API Key",danger=true,enabled=!busy){dialog="删除密钥"}
                }
            }
            Note("密钥加密保存在本机，仅通过 HTTPS 请求头发给 Wallhaven API。启动时会在后台静默恢复并验证已保存密钥；网络暂时不可用时可稍后重试。不用于图片、访客请求或分享，请勿截图或转发。")
            if(s.verified) Inset {
                ToggleRow("允许选择敏感和成人分级",s.enabled){ if(it) dialog="内容授权" else { s.setConsent(false);s.updateReveal(false);refresh() } }
                if(s.enabled) ToggleRow("直接显示敏感和成人缩略图",s.reveal){s.updateReveal(it)}
            }
            Inset { Setting(Icons.Rounded.OpenInNew,"前往官网获取密钥"){visit("https://wallhaven.cc/settings/api")} }
        } else {
            Text("设置",Modifier.semantics {heading()},fontSize=32.sp,fontWeight=FontWeight.Bold)
            Inset {
                Setting(Icons.Rounded.AccountCircle,"Wallhaven",status,action=navigate)
                Line(); Setting(Icons.Rounded.VisibilityOff,"敏感内容"){dialog="敏感内容"}
            }
            Inset {
                Picker(Icons.Rounded.Contrast,"外观",listOf("跟随系统","浅色","深色"),s.theme){s.theme=it;s.preferences()}
                Line(); Picker(Icons.Rounded.SwapVert,"默认排序",orders,s.defaultSort){s.defaultSort=it;s.preferences();msg="下次启动时生效"}
                Line(); Picker(Icons.Rounded.OpenInFull,"默认缩放",listOf("填满屏幕","完整图片"),if(s.fit)1 else 0){s.fit=it==1;s.preferences()}
                Line(); Setting(Icons.Rounded.GridView,"小组件"){dialog="小组件"}
            }
            Inset {
                Setting(Icons.Rounded.Info,"关于本应用"){dialog="关于本应用"}
                Line(); Setting(Icons.Rounded.Language,"连接诊断",enabled=!busy){task { val page=wallPage(Options(),1,null,null); "公共图库正常 · ${page.rows.size} 张" }}
                Line(); Setting(Icons.Rounded.Share,"分享本应用") {
                    launch(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"岚镜 https://github.com/Louisvuittonty/lanjing"),"分享本应用"))
                }
                Line(); Setting(Icons.Rounded.Email,"发送反馈"){visit("https://github.com/Louisvuittonty/lanjing/issues/new")}
                Line(); Setting(Icons.Rounded.Explore,"访问 wallhaven.cc"){visit("https://wallhaven.cc/")}
            }
            Note("本机存储")
            Inset {
                Setting(Icons.Rounded.Storage,"清除原图缓存",if(disk<0) "读取中" else "%.1f MiB".format(disk/1048576.0),enabled=!busy && disk>0){dialog="清除原图缓存"}
                Line(); Setting(Icons.Rounded.Restore,"恢复全部屏蔽壁纸","${s.blocked.size} 张",enabled=s.blocked.isNotEmpty()){dialog="恢复屏蔽"}
            }
            Note("原图优先读取本机缓存，上限 512 MiB，单张上限 50 MiB。收藏仅在本机保存。")
            Note("岚镜  ·  版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        }
    }
    if(dialog.isNotEmpty()) {
        val description=when(dialog) {
            "删除密钥"->"将关闭敏感内容访问。不会在 Wallhaven 撤销密钥，也不会删除收藏。"
            "内容授权"->"仅在已达到所在地法定成年年龄，且当地法律允许时开启。授权后仍需主动选择分级，不会绕过原站限制。"
            "清除原图缓存"->"不会删除收藏或已保存的照片。下次查看可能需要重新下载。"
            "恢复屏蔽"->"恢复显示已屏蔽的壁纸，仍受当前授权限制。"
            "小组件"->"长按桌面，选择小组件 → 岚镜 · 随机壁纸。点刷新图标换图，只使用安全图库。"
            "敏感内容"->"默认安全（SFW）。敏感（Sketchy）可能不宜公开查看；成人（NSFW）限合法成年人。先在 Wallhaven 验证密钥并确认授权。分级来自社区，可能有误，可在详情中屏蔽。"
            else->"岚镜是独立的第三方客户端，作品权利归原作者。轻点壁纸隐藏控件，双击或捏合缩放，上滑查看相似壁纸。保存的是原图。请勿在反馈中提供密钥。"
        }
        val confirm=dialog in listOf("删除密钥","内容授权","清除原图缓存","恢复屏蔽")
        GlassAlertDialog(onDismissRequest={dialog=""},title={Text(dialog)},text={Text(description)},
            dismissButton={if(confirm) TextButton({dialog=""}) { Text("取消") }},confirmButton={TextButton({
                when(dialog) {
                    "删除密钥"->{s.lock();refresh();task { s.forget();"已删除本机密钥" }}
                    "清除原图缓存"->task {clearCache(s.context);disk=cacheSize(s.context);"已清除原图缓存"}
                    "恢复屏蔽"->s.restore()
                    "内容授权"->if(s.verified)s.setConsent(true)
                };dialog=""
            }) { Text(if(dialog=="内容授权") "我已成年，且当地法律允许" else if(confirm)dialog else "好",color=if(dialog in listOf("删除密钥","清除原图缓存"))c.error else c.primary) }})
    }
}
