package io.github.louisvuittonty.lanjing

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal fun defaultPurityRailExpanded()=false
internal fun relatedPeek(viewport:Dp,bottomInset:Dp)=minOf(bottomInset+62.dp,viewport*.23f)
internal fun relatedProgress(distancePx:Int,travelPx:Int) =
    (distancePx.toFloat()/travelPx.coerceAtLeast(1)).coerceIn(0f,1f)

internal fun Modifier.shieldTouches()=pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

@Composable internal fun RelatedHandle(open:()->Unit,modifier:Modifier=Modifier) {
    val source=remember { MutableInteractionSource() }
    Box(modifier.size(width=84.dp,height=44.dp)
        .clickable(source,null,role=Role.Button,onClickLabel="展开相似图",onClick=open),
        contentAlignment=Alignment.BottomCenter) {
        Box(Modifier.padding(bottom=6.dp).size(width=38.dp,height=4.dp)
            .shadow(3.dp,CircleShape).background(Color.White.copy(.85f),CircleShape))
    }
}

@Composable internal fun RelatedGallery(
    feed:Feed, s:Store, state:LazyStaggeredGridState, enabled:Boolean,
    previewHeight:Dp, viewportHeight:Dp, bottom:Dp,
    preview:@Composable BoxScope.()->Unit, open:(Wall)->Unit, retry:()->Unit,
    modifier:Modifier=Modifier
) {
    val scope=rememberCoroutineScope()
    val walls=feed.rows.filter { s.visible(it) }
    val gutter=safeChrome().only(WindowInsetsSides.Horizontal)
    LazyVerticalStaggeredGrid(StaggeredGridCells.Fixed(2),state=state,userScrollEnabled=enabled,
        modifier=modifier.fillMaxSize().windowInsetsPadding(gutter),
        contentPadding=PaddingValues(bottom=bottom+12.dp),verticalItemSpacing=4.dp,
        horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        item(key="photo",span=StaggeredGridItemSpan.FullLine) {
            Box(Modifier.fillMaxWidth().height(previewHeight)) { preview() }
        }
        items(walls,key={"wall:${it.id}"}) { item ->
            val source=remember { MutableInteractionSource() }
            Box(Modifier.fillMaxWidth().aspectRatio(item.ratio.coerceIn(.48f,1.53f))
                .pressBounce(source).clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(source,null,onClickLabel="打开壁纸详情") { if(s.visible(item)) open(item) }) {
                Thumb(item,s)
            }
        }
        item(key="related-footer",span=StaggeredGridItemSpan.FullLine) {
            // Even one row (or an error) can be pulled up to the fixed header.
            Box(Modifier.fillMaxWidth().heightIn(min=if(walls.size<3) viewportHeight else 64.dp)
                .padding(16.dp),contentAlignment=Alignment.TopCenter) {
                val error=feed.error
                when {
                    feed.busy -> CircularProgressIndicator(Modifier.size(27.dp))
                    error!=null -> TextButton({ if(walls.isEmpty()) retry() else feed.load(scope,s) }) { Text("$error · 重试") }
                    feed.next!=null -> {
                        LaunchedEffect(feed,feed.next) { feed.load(scope,s) }
                        TextButton({feed.load(scope,s)}) { Text("加载更多") }
                    }
                    walls.isEmpty() -> Text("没有符合条件的壁纸",color=Color.White)
                    else -> Text("已看到最后一张",color=Color.White)
                }
            }
        }
    }
}
