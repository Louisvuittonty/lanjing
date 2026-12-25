package io.github.louisvuittonty.lanjing

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.pager.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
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
            MaterialTheme(colorScheme = glassScheme(dark)) {
                Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background) { Library(store) }
            }
        }
    }
}


// Only the foreground screen owns the window flags, including nested details.
@Composable internal fun SystemBarIcons(darkIcons:Boolean) {
    val view=androidx.compose.ui.platform.LocalView.current
    val activity=androidx.compose.ui.platform.LocalContext.current as? ComponentActivity ?: return
    SideEffect {
        WindowCompat.getInsetsController(activity.window,view).apply {
            isAppearanceLightStatusBars=darkIcons
            isAppearanceLightNavigationBars=darkIcons
        }
    }
}

// Session state, independent of sort, search query, and asynchronous authorization.
@Composable internal fun rememberPurityRail() = remember { mutableStateOf(defaultPurityRailExpanded()) }
internal val SortRowHeight=TopControlSize
internal val PageHeaderHeight=50.dp
internal val LocalGridPadding = compositionLocalOf<PaddingValues?> { null }

internal val MenuTop = 6.dp
private val GridGap = 10.dp

internal fun immersiveGridPadding(menuInsets:WindowInsets, dockInsets:WindowInsets, density:Density, controlsHeight:Dp, hasDock:Boolean) =
    with(density) {
        PaddingValues(
            top=menuInsets.getTop(this).toDp()+MenuTop+controlsHeight+GridGap,
            bottom=dockInsets.getBottom(this).toDp()+(if (hasDock) DockHeight+8.dp else 12.dp)
        )
    }

@Composable fun Library(s:Store) {
    var root by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<Wall?>(null) }
    var filter by remember { mutableStateOf(false) }
    var account by remember { mutableStateOf(false) }
    var homeRail by rememberPurityRail()
    var searchRail by rememberPurityRail()
    val scope=rememberCoroutineScope()
    // Cold-launch restore is silent, key stays in EncryptedSharedPreferences, and consent is not auto-granted.
    LaunchedEffect(Unit) {
        repeat(3) { attempt ->
            s.restoreSaved()
            if (s.verified || attempt == 2) return@LaunchedEffect
            delay((attempt + 1) * 1500L)
        }
    }
    val pager=rememberPagerState(initialPage=s.defaultSort) { orders.size }
    var base by remember { mutableStateOf(Options(sort=s.defaultSort,period=2)) }
    val pages=remember { List(orders.size) { Feed(base.copy(sort=it)) } }
    val results=remember { Feed(Options(sort=4,period=2)) }
    val landing=searching && results.opt.q.isEmpty()
    val tab=if(searching) SEARCH else root
    fun submit(raw:String) {
        val q=raw.trim(); if(q.isEmpty()) return
        detail=null; searching=true; draft=q; s.record(q)
        results.reload(scope,s,Options(q=q,sort=4,period=2))
    }
    fun toLanding() { detail=null; draft=""; results.reset(Options(sort=4,period=2)); searching=true }
    fun cancel() { searching=false; draft=""; results.reset(Options(sort=4,period=2)) }
    fun back() {
        when {
            account->account=false
            searching && !landing->toLanding()
            searching->cancel()
            else->root=0
        }
    }
    fun applyOptions(opt:Options) {
        if(searching) results.reload(scope,s,opt)
        else {
            base=opt
            pages.forEachIndexed { i,f ->
                val next=opt.copy(sort=i)
                if(i==pager.currentPage) f.reload(scope,s,next) else f.reset(next)
            }
        }
    }
    fun resetAuthorization() {
        detail=null
        base=base.copy(rating=4)
        pages.forEachIndexed { i,f-> f.reset(base.copy(sort=i)) }
        results.reset(results.opt.copy(rating=4))
    }
    LaunchedEffect(s.enabled) { if(!s.enabled && (base.rating!=4 || results.opt.rating!=4)) resetAuthorization() }
    LaunchedEffect(tab,pager.settledPage,base,account,results.opt) {
        val f=when(tab) { 0->pages[pager.settledPage]; SEARCH->if(!landing)results else null;else->null }
        if(f!=null && !account && !f.busy && f.error==null && f.rows.isEmpty() && f.next==null && (f.opt.rating==4 || s.access()!=null)) f.reload(scope,s)
    }
    BackHandler(detail==null && (tab!=0 || account)) { back() }
    val keyboardVisible=WindowInsets.ime.getBottom(LocalDensity.current)>0
    val dockVisible=!keyboardVisible && detail==null && !landing && !account
    val backdrop = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dockVisible) rememberGraphicsLayer() else null
    var backdropOrigin by remember { mutableStateOf(Offset.Zero) }
    val chromeInsets = WindowInsets.navigationBars.union(WindowInsets.mandatorySystemGestures)
        .union(WindowInsets.displayCutout).union(WindowInsets.ime)
    val capture = if (backdrop == null) Modifier else Modifier
        .onGloballyPositioned { backdropOrigin = it.positionInRoot() }
        .drawWithContent {
            backdrop.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop)
        }
    val scheme=MaterialTheme.colorScheme
    var homeControlsHeight by remember { mutableStateOf(SortRowHeight) }
    val density=LocalDensity.current
    val menuInsets=WindowInsets.statusBars.union(WindowInsets.displayCutout)
    var searchControlsHeight by remember { mutableStateOf(PageHeaderHeight) }
    val showSearchResults=tab==SEARCH && !landing && !account
    val homeGridPadding=immersiveGridPadding(menuInsets,chromeInsets,density,homeControlsHeight,dockVisible)
    val searchGridPadding=immersiveGridPadding(menuInsets,chromeInsets,density,searchControlsHeight,dockVisible)
    if(detail==null) SystemBarIcons(!scheme.night)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().then(capture)) {
            if(tab==0 && !account && detail==null) {
                CompositionLocalProvider(LocalListEnd provides if(dockVisible) DockHeight+8.dp else 12.dp,
                    LocalGridPadding provides homeGridPadding) {
                    HorizontalPager(state=pager,modifier=Modifier.fillMaxSize().padding(horizontal=16.dp),pageSpacing=12.dp,
                        flingBehavior=PagerDefaults.flingBehavior(state=pager,snapPositionalThreshold=.22f),
                        verticalAlignment=Alignment.Top) { page ->
                        val f=pages[page]
                        FeedGrid(f,s) { if(!pager.isScrollInProgress && page==pager.settledPage) detail=it }
                    }
                }
            }
            if(showSearchResults && detail==null) {
                CompositionLocalProvider(LocalGridPadding provides searchGridPadding) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(menuInsets.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal=16.dp)) { FeedGrid(results,s){detail=it} }
                }
            }
            if(tab==1 && !account) {
                Favorites(s,menuInsets,chromeInsets,dockVisible){detail=it}
            } else CompositionLocalProvider(LocalListEnd provides if(dockVisible) DockHeight+8.dp else 12.dp) {
                Column(Modifier.fillMaxSize().padding(start=16.dp,end=16.dp,top=MenuTop)
                    .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))) {
                when {
                    account -> Settings(s,true,{account=false},::resetAuthorization)
                    tab==0 -> {
                        val index=pager.currentPage
                        Column(Modifier.onSizeChanged { homeControlsHeight=with(density) { it.height.toDp() } }) {
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                                Strip(orders.mapIndexed { i,v-> if(i==3) "$v · ${periods[base.period]}" else v },index,
                                    Modifier.weight(1f).height(TopControlSize),base.period,{applyOptions(base.copy(period=it))},
                                    index+pager.currentPageOffsetFraction) { scope.launch { pager.animateScrollToPage(it) } }
                                Fold(homeRail){homeRail=!homeRail}
                            }
                            AnimatedVisibility(homeRail) { PurityRail(s,base,{account=true},{filter=true},::applyOptions) }
                        }
                    }
                    tab==2 -> Settings(s,false,{account=true},::resetAuthorization)
                    landing -> SearchBox(draft,{draft=it},s,::submit,::cancel)
                    else -> Column(Modifier.onSizeChanged { searchControlsHeight=with(density) { it.height.toDp() } }) {
                        PageHeader("“${results.opt.q}” 的搜索结果",::back,glassTitle=true) { Fold(searchRail){searchRail=!searchRail} }
                        AnimatedVisibility(searchRail) { PurityRail(s,results.opt,{account=true},{filter=true},::applyOptions) }
                    }
                }
                }
            }
        }
        if(dockVisible) GlassDock(tab,{ dest ->
            if(dest==SEARCH) toLanding() else { cancel();root=dest }
        },backdrop,backdropOrigin,Modifier.align(Alignment.BottomCenter).windowInsetsPadding(chromeInsets)
            .padding(start=14.dp,end=14.dp,bottom=8.dp).widthIn(max=480.dp))
        if(filter) Filters(if(searching) results.opt else base.copy(sort=pager.currentPage),searching,{filter=false}) {
            filter=false; applyOptions(it)
        }
        detail?.let { wall ->
            if(s.visible(wall)) key(wall.id) {
                Detail(wall,s,{detail=null},::submit,if(searching) ::toLanding else null)
            } else LaunchedEffect(wall) { detail=null }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun FeedGrid(feed:Feed,s:Store,open:(Wall)->Unit) {
    val scope=rememberCoroutineScope()
    val refreshing=feed.busy && feed.rows.isEmpty()
    val pullState=rememberPullToRefreshState()
    val refresh={feed.reload(scope,s)}
    PullToRefreshBox(state=pullState,isRefreshing=refreshing,onRefresh=refresh,
        modifier=Modifier.fillMaxSize().semantics {
            customActions=listOf(CustomAccessibilityAction("刷新") { refresh();true })
        },indicator={
            PullToRefreshDefaults.Indicator(state=pullState,isRefreshing=refreshing,
                modifier=Modifier.align(Alignment.TopCenter).padding(top=LocalGridPadding.current?.calculateTopPadding() ?: 10.dp))
        }) {
        Gallery(feed.rows.filter { s.visible(it) },feed,{feed.load(scope,s)},open,s)
    }
}

@Composable fun Gallery(walls:List<Wall>,feed:Feed?,more:()->Unit,open:(Wall)->Unit,s:Store) {
    val state=feed?.grid ?: rememberLazyStaggeredGridState()
    LazyVerticalStaggeredGrid(StaggeredGridCells.Adaptive(148.dp),state=state,
        contentPadding=LocalGridPadding.current ?: PaddingValues(top=10.dp,bottom=LocalListEnd.current),verticalItemSpacing=12.dp,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        items(walls,key={it.id}) { w ->
            val src=remember { MutableInteractionSource() }
            Box(Modifier.fillMaxWidth().pressBounce(src).aspectRatio(w.ratio.coerceIn(.48f,1.53f)).clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant).clickable(src,null,onClickLabel="打开壁纸详情") { open(w) }) {
                Thumb(w,s)
                if(s.favorites.any { it.id==w.id }) Icon(Icons.Rounded.Favorite,"已收藏",Modifier.align(Alignment.TopEnd).padding(8.dp).size(29.dp).background(Color.Black.copy(.28f),CircleShape).padding(5.dp),Color.White)
            }
        }
        item(span=StaggeredGridItemSpan.FullLine) {
            Box(Modifier.fillMaxWidth().padding(14.dp),contentAlignment=Alignment.Center) {
                when {
                    feed?.busy==true -> if(walls.isNotEmpty()) CircularProgressIndicator() else Spacer(Modifier.height(60.dp))
                    feed?.error!=null -> TextButton(more) { Text("${feed.error} · 重试") }
                    feed?.next!=null -> { LaunchedEffect(feed,feed.next) { more() }; TextButton(more) { Text("加载更多") } }
                    walls.isEmpty() -> Text(if(feed==null) "暂无匹配的收藏 · 在详情点爱心收藏" else "没有符合条件的壁纸")
                    else -> Text(if(feed==null) "没有更多内容了" else "已看到最后一张 · 下拉可刷新")
                }
            }
        }
    }
}
