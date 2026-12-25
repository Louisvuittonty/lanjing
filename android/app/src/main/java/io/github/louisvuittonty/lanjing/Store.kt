package io.github.louisvuittonty.lanjing

import android.content.Context
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.*
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.*
import org.json.JSONArray

class Feed(initial:Options) {
    var opt by mutableStateOf(initial)
    var grid by mutableStateOf(LazyStaggeredGridState())
    var rows by mutableStateOf(emptyList<Wall>())
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var next by mutableStateOf<Int?>(null)
    private var seed:String?=null
    private var active:Job?=null
    private var revision=0
    fun reset(options:Options) {
        revision++; active?.cancel(); busy=false; error=null; next=null; seed=null
        rows=emptyList(); opt=options; grid=LazyStaggeredGridState()
    }
    fun reload(scope:CoroutineScope,s:Store,options:Options=opt) {
        reset(options); next=1; load(scope,s)
    }
    fun load(scope:CoroutineScope,s:Store) {
        if(busy) return
        val page=next ?: return
        val stamp=revision
        busy=true; error=null
        active=scope.launch {
            try {
                val data=wallPage(opt,page,seed,s.access())
                ensureActive()
                if(stamp!=revision) return@launch
                rows=(rows+data.rows).distinctBy { it.id }
                seed=data.seed
                next=if(page<data.last && data.rows.isNotEmpty() && (opt.sort!=0 || seed!=null)) page+1 else null
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) {
                if(stamp==revision) {
                    if(e is ApiFailure && e.reason=="密钥未获授权" && opt.rating!=4) s.lock()
                    error=(e as? ApiFailure)?.reason ?: "无法加载，请检查网络或筛选条件"
                }
            } finally { if(stamp==revision) busy=false }
        }
    }
}

class Store(val context:Context) {
    private val p=context.getSharedPreferences("local",0)
    private val vault by lazy {
        val master=MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(context,"account",master,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    }
    private fun array(key:String)=runCatching { JSONArray(p.getString(key,"[]") ?: "[]") }.getOrDefault(JSONArray())
    var theme by mutableIntStateOf(p.getInt("theme",0))
    var defaultSort by mutableIntStateOf(p.getInt("sort",1))
    var fit by mutableStateOf(p.getBoolean("fit",false))
    var blocked by mutableStateOf(p.getStringSet("blocked",emptySet()).orEmpty().toSet())
    var history by mutableStateOf(array("history").let { a -> List(a.length()) { a.optString(it) } })
    var favorites by mutableStateOf(array("favorites").let { a ->
        (0 until a.length()).mapNotNull { runCatching { Wall(a.getJSONObject(it)) }.getOrNull() }.distinctBy { it.id }
    })
    val shelves=mutableStateMapOf<String,List<Wall>>()
    var verified by mutableStateOf(false); private set
    // Consent is explicit and scoped to the encrypted key; it survives process death.
    var enabled by mutableStateOf(p.getBoolean("consent",false))
        private set
    var reveal by mutableStateOf(p.getBoolean("reveal",false))
        private set
    var saved by mutableStateOf(p.getBoolean("saved",false))
    private var key:String?=null
    fun access()=if(verified && enabled) key else null
    fun visible(w:Wall)=w.id !in blocked && (w.purity=="sfw" || access()!=null)
    fun preferences() { p.edit().putInt("theme",theme).putInt("sort",defaultSort).putBoolean("fit",fit).apply() }
    fun toggle(w:Wall) {
        if(!visible(w)) return
        favorites=if(favorites.any { it.id==w.id }) favorites.filterNot { it.id==w.id } else listOf(w)+favorites
        p.edit().putString("favorites",JSONArray(favorites.map { it.json }).toString()).apply()
    }
    fun block(id:String) { blocked=blocked+id; p.edit().putStringSet("blocked",blocked).apply() }
    fun unblock(id:String) { blocked=blocked-id; p.edit().putStringSet("blocked",blocked).apply() }
    fun restore() { blocked=emptySet(); p.edit().remove("blocked").apply() }
    fun removeQuery(q:String) {
        history=history.filterNot { it==q }
        p.edit().putString("history",JSONArray(history).toString()).apply()
    }
    fun record(q:String) {
        history=if(q.isEmpty()) emptyList() else recentQueries(history,q)
        p.edit().putString("history",JSONArray(history).toString()).apply()
    }
    fun lock() { verified=false; key=null }
    fun setConsent(value:Boolean) {
        enabled=value
        if (!value) reveal=false
        p.edit().putBoolean("consent",value).putBoolean("reveal",reveal).apply()
    }
    fun updateReveal(value:Boolean) {
        reveal=value
        p.edit().putBoolean("reveal",value).apply()
    }
    /** Restore only an already saved key and previously explicit consent. Never grants a new key. */
    suspend fun restoreSaved() {
        val value=withContext(Dispatchers.IO) { vault.getString("value",null).orEmpty() }
        if (!saved || value.isEmpty()) return
        try {
            verifyKey(value)
            currentCoroutineContext().ensureActive()
            key=value; verified=true
        } catch (e:CancellationException) { throw e }
        catch (_:Exception) { verified=false; key=null }
    }
    suspend fun connect(raw:String) {
        val value=raw.trim().ifEmpty { withContext(Dispatchers.IO) { vault.getString("value",null).orEmpty() } }
        if(!value.matches(Regex("[a-zA-Z0-9]{16,256}"))) throw ApiFailure("请输入 16–256 位英文字母或数字")
        verifyKey(value)
        withContext(Dispatchers.IO) {
            check(vault.edit().putString("value",value).commit())
            p.edit().putBoolean("saved",true).apply()
        }
        lock(); key=value; verified=true; saved=true
        // A newly entered key never inherits consent from an older key.
        setConsent(false); updateReveal(false)
    }
    suspend fun forget() {
        lock(); setConsent(false); updateReveal(false)
        withContext(Dispatchers.IO) {
            check(vault.edit().remove("value").commit())
            p.edit().remove("saved").remove("consent").remove("reveal").apply()
        }
        saved=false
    }
}

fun recentQueries(history:List<String>,q:String)=(listOf(q.trim())+history).filter { it.isNotBlank() }.distinct().take(12)
