package io.github.louisvuittonty.lanjing

import java.net.*
import java.io.ByteArrayOutputStream
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.*
import org.json.JSONObject
import kotlinx.coroutines.*

val periods = listOf("最近1天","最近3天","最近1周","最近1个月","最近3个月","最近6个月","最近1年")
private val ranges = listOf("1d","3d","1w","1M","3M","6M","1y")
private val sorts = listOf("random","date_added","hot","toplist","favorites","views")
private val ratios = listOf("","portrait","landscape","1x1","21x9")
private val limits = listOf("","1920x1080","1080x1920","3840x2160")
val idPattern = Regex("[a-zA-Z0-9]{6}")
fun bitFor(value:String) = when(value) { "sfw" -> 4; "sketchy" -> 2; "nsfw" -> 1; else -> 0 }
fun flip(mask:Int,bit:Int) = (mask xor bit).takeIf { it in 1..7 } ?: mask

data class Options(val sort:Int=1,val q:String="",val period:Int=3,val category:Int=7,
                   val rating:Int=4,val ratio:Int=0,val minimum:Int=0,val asc:Boolean=false) {
    fun request(page:Int,seed:String?):String {
        require(page>0 && rating in 1..7 && category in 1..7)
        val p = linkedMapOf("categories" to category.toString(2).padStart(3,'0'),
            "purity" to rating.toString(2).padStart(3,'0'),"sorting" to sorts[sort],
            "order" to if(asc && sort!=0) "asc" else "desc", "page" to page.toString())
        if(q.isNotBlank()) p["q"]=q.trim()
        if(sort==3) p["topRange"]=ranges[period]
        if(ratio!=0) p["ratios"]=ratios[ratio]
        if(minimum!=0) p["atleast"]=limits[minimum]
        if(sort==0 && page>1) { require(seed!=null && idPattern.matches(seed)); p["seed"]=seed }
        return "search?"+p.entries.joinToString("&") { it.key+"="+URLEncoder.encode(it.value,"UTF-8").replace("+","%20") }
    }
}

fun validImage(raw:String,host:String) = runCatching {
    val url=URI(raw)
    url.scheme=="https" && url.rawAuthority==host && url.path.startsWith("/") && !raw.contains('\\')
}.getOrDefault(false)

class Wall(val json:JSONObject) {
    val id=json.getString("id")
    val path=json.getString("path")
    val thumb=json.getJSONObject("thumbs").getString("large")
    val purity=json.getString("purity").lowercase()
    val ratio=json.optInt("dimension_x",1).coerceAtLeast(1).toFloat()/json.optInt("dimension_y",1).coerceAtLeast(1)
    init {
        require(idPattern.matches(id) && bitFor(purity)!=0)
        require(validImage(path,"w.wallhaven.cc") && validImage(thumb,"th.wallhaven.cc"))
    }
}
class ApiFailure(val reason:String):Exception(reason)
private object Quota {
    val times=ArrayDeque<Long>()
    @Volatile var retry=0L
    @Synchronized fun check() {
        val now=android.os.SystemClock.elapsedRealtime()
        while(times.isNotEmpty() && now-times.first()>=60000) times.removeFirst()
        if(now<retry || times.size>=44) throw ApiFailure("请求太频繁，请稍后再试")
        times.addLast(now)
    }
}
private suspend fun api(endpoint:String,key:String?) = withContext(Dispatchers.IO) {
    Quota.check()
    val http=URL("https://wallhaven.cc/api/v1/$endpoint").openConnection() as HttpURLConnection
    try {
        http.instanceFollowRedirects=false; http.useCaches=false
        http.connectTimeout=12000; http.readTimeout=18000
        http.setRequestProperty("User-Agent","Lanjing-Android/1.0 (Unofficial Wallhaven client)")
        http.setRequestProperty("Accept","application/json")
        if(key!=null) http.setRequestProperty("X-API-Key",key)
        when(val status=http.responseCode) {
            200 -> Unit
            401 -> throw ApiFailure("密钥未获授权")
            429 -> {
                Quota.retry=android.os.SystemClock.elapsedRealtime()+http.getHeaderFieldInt("Retry-After",60).coerceIn(1,3600)*1000L
                throw ApiFailure("访问频繁，请稍后再试")
            }
            else -> throw ApiFailure("Wallhaven 返回 $status")
        }
        require(http.contentType?.startsWith("application/json")==true)
        val buf=ByteArray(8192); val out=ByteArrayOutputStream()
        http.inputStream.use { input ->
            while(true) {
                ensureActive()
                val n=input.read(buf); if(n<0) break
                require(out.size()+n<=4194304); out.write(buf,0,n)
            }
        }
        JSONObject(out.toString("UTF-8"))
    } finally { http.disconnect() }
}

data class Page(val rows:List<Wall>,val last:Int,val seed:String?)
suspend fun wallPage(opt:Options,page:Int,seed:String?,key:String?):Page {
    val body=api(opt.request(page,seed),if(opt.rating==4) null else requireNotNull(key))
    val meta=body.getJSONObject("meta"); require(meta.getInt("current_page")==page)
    val data=body.getJSONArray("data")
    val rows=List(data.length()) { Wall(data.getJSONObject(it)) }
    require(rows.all { bitFor(it.purity) and opt.rating != 0 })
    return Page(rows,meta.getInt("last_page"),meta.optString("seed").takeIf(idPattern::matches) ?: seed)
}
suspend fun fetchDetail(w:Wall,key:String?):Wall {
    val body=api("w/"+w.id,if(w.purity=="sfw") null else requireNotNull(key))
    return Wall(body.getJSONObject("data")).also { require(it.id==w.id && it.purity==w.purity) }
}
suspend fun verifyKey(key:String) {
    val info=api("settings",key).getJSONObject("data")
    require(info.getInt("per_page") in 1..1000 && info.has("thumb_size"))
    info.getJSONArray("purity"); info.getJSONArray("categories")
}
