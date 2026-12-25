package io.github.louisvuittonty.lanjing

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import coil3.compose.AsyncImage
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        setContent {
            val store = remember { Store(applicationContext) }
            val dark = when(store.theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = false
                }
            }
            MaterialTheme(colorScheme = glassScheme(dark)) {
                Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) { Library(store) }
            }
        }
    }
}

val tabs = listOf("首页","发现","搜索","收藏","设置")
val icons = listOf(Icons.Rounded.Home,Icons.Rounded.Explore,Icons.Rounded.Search,Icons.Rounded.Favorite,Icons.Rounded.Settings)
val orders = listOf("随机","最新","热门","排行榜","收藏最多","浏览最多")

@Composable fun Strip(labels:List<String>,current:Int,choose:(Int)->Unit) {
    LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(vertical=3.dp)) {
        items(labels.size) { i ->
            val selected=current==i; val source=remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val scale by androidx.compose.animation.core.animateFloatAsState(if(source.collectIsPressedAsState().value).95f else 1f, spring(stiffness=650f),label="segment")
            Surface(Modifier.graphicsLayer { scaleX=scale;scaleY=scale }.clip(CircleShape).clickable(interactionSource=source,indication=null){choose(i)},
                shape=CircleShape,color=if(selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                shadowElevation=if(selected) 3.dp else 0.dp) {
                Text(labels[i],Modifier.padding(horizontal=16.dp,vertical=9.dp),color=MaterialTheme.colorScheme.onSurface,fontSize=13.sp,fontWeight=if(selected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable fun Library(s:Store) {
    var tab by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<Wall?>(null) }
    var filter by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    val home = remember { Feed(Options(sort=s.defaultSort)) }
    val results = remember { Feed(Options(sort=4)) }
    val feed = if(tab==2) results else home
    val scope = rememberCoroutineScope()
    fun search(q:String) {
        draft=q.trim()
        if(draft.isEmpty()) return
        detail=null; tab=2; s.record(draft)
        results.reload(scope,s,results.opt.copy(q=draft))
    }
    LaunchedEffect(Unit) { home.reload(scope,s) }
    BackHandler(detail==null && tab!=0) { tab=0 }
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val dockVisible = !keyboardVisible && detail == null
    val backdrop = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dockVisible) rememberGraphicsLayer() else null
    var backdropOrigin by remember { mutableStateOf(Offset.Zero) }
    val chromeInsets = WindowInsets.navigationBars.union(WindowInsets.mandatorySystemGestures)
        .union(WindowInsets.displayCutout).union(WindowInsets.ime)
    val contentInsets = WindowInsets.safeDrawing.union(chromeInsets)
    val capture = if (backdrop == null) Modifier else Modifier
        .onGloballyPositioned { backdropOrigin = it.positionInRoot() }
        .drawWithContent {
            backdrop.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop)
        }
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalListEnd provides if (dockVisible) DockHeight + 24.dp else 12.dp) {
            Column(Modifier.fillMaxSize().then(capture).background(scheme.background)
                .windowInsetsPadding(contentInsets).padding(horizontal=16.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.padding(top=8.dp)) {
                    Text(if(tab==0) "岚镜" else tabs[tab],Modifier.weight(1f),fontSize=31.sp,fontWeight=FontWeight.Bold)
                    if(tab==0 || tab==2) {
                        if(tab==0 || results.opt.q.isNotEmpty()) IconButton({feed.reload(scope,s)}) { Icon(Icons.Rounded.Refresh,"刷新") }
                        IconButton({filter=true}) { Icon(Icons.Rounded.Tune,"筛选") }
                    }
                }
                when(tab) {
                    1 -> Discover(s,::search)
                    4 -> Settings(s) {
                        detail=null
                        results.reset(Options(sort=4)); draft=""
                        home.reload(scope,s,Options(sort=s.defaultSort))
                    }
                    else -> {
                        if(tab==2) SearchBox(draft,{draft=it},s,::search) {
                            draft=""; results.reset(Options(sort=4))
                        }
                        if(tab!=3 && (tab!=2 || results.opt.q.isNotEmpty())) {
                            Strip(orders,feed.opt.sort) { feed.reload(scope,s,feed.opt.copy(sort=it)) }
                            if(feed.opt.sort==3) Strip(periods,feed.opt.period) { feed.reload(scope,s,feed.opt.copy(period=it)) }
                        }
                        val walls = (if(tab==3) s.favorites else feed.rows).filter { s.visible(it) }
                        if(tab==3) Text("本机收藏  ·  ${walls.size}",color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(vertical=12.dp))
                        if(tab!=2 || results.opt.q.isNotEmpty()) {
                            Gallery(walls,if(tab==3) null else feed,{feed.load(scope,s)},{detail=it},s)
                        }
                    }
                }
            }
        }
        if (dockVisible) GlassDock(tab, { tab = it }, backdrop, backdropOrigin,
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(chromeInsets)
                .padding(start = 14.dp, end = 14.dp, bottom = 7.dp).widthIn(max = 480.dp))
        if(filter) Filters(feed.opt,s,{filter=false}) {
            if(tab==2 && draft.isBlank()) results.reset(it.copy(q=""))
            else if(tab==2) { results.reset(it); search(draft) }
            else feed.reload(scope,s,it)
            filter=false
        }
        detail?.takeIf { s.visible(it) }?.let { key(it.id) { Detail(it,s,{detail=null},::search) } }
        if (!scheme.night && !keyboardVisible) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .windowInsetsBottomHeight(WindowInsets.navigationBars)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color.Transparent, Ink.copy(alpha = .44f)))))
        }
    }
}

@Composable private fun Gallery(walls:List<Wall>,feed:Feed?,more:()->Unit,open:(Wall)->Unit,s:Store) {
    val state=feed?.grid ?: rememberLazyStaggeredGridState()
    LazyVerticalStaggeredGrid(StaggeredGridCells.Adaptive(148.dp),state=state,
        contentPadding=PaddingValues(top=10.dp,bottom=LocalListEnd.current),verticalItemSpacing=12.dp,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        items(walls,key={it.id}) { w ->
            Box(Modifier.fillMaxWidth().aspectRatio(w.ratio.coerceIn(.48f,1.53f)).clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant).clickable { open(w) }) {
                Thumb(w,s)
                if(s.favorites.any { it.id==w.id }) Icon(Icons.Rounded.Favorite,"已收藏",Modifier.align(Alignment.TopEnd).padding(8.dp).size(29.dp).background(Color.Black.copy(.28f),CircleShape).padding(5.dp),Color.White)
            }
        }
        item(span=StaggeredGridItemSpan.FullLine) {
            Box(Modifier.fillMaxWidth().padding(14.dp),contentAlignment=Alignment.Center) {
                when {
                    feed?.busy==true -> CircularProgressIndicator()
                    feed?.error!=null -> TextButton(more) { Text("${feed.error} · 重试") }
                    feed?.next!=null -> { LaunchedEffect(feed,feed.next) { more() }; TextButton(more) { Text("加载更多") } }
                    walls.isEmpty() -> Text(if(feed==null) "还没有收藏，打开壁纸点爱心即可收藏" else "没有符合条件的壁纸")
                    else -> Text("已经到底了")
                }
            }
        }
    }
}
