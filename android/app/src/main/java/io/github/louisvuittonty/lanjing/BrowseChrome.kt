package io.github.louisvuittonty.lanjing

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

val orders = listOf("随机","最新","热门","排行榜","收藏最多","浏览最多")

@Composable fun Strip(labels:List<String>,current:Int,modifier:Modifier=Modifier,period:Int?=null,
                      changePeriod:(Int)->Unit={},progress:Float=current.toFloat(),choose:(Int)->Unit) {
    val scroll=rememberScrollState()
    var menu by remember(current) { mutableStateOf(false) }
    val bounds=remember(labels) { mutableStateMapOf<Int,IntRange>() }
    val a=bounds[progress.toInt()] ?: 0..0
    val b=bounds[progress.toInt()+1] ?: a
    val t=progress%1f
    val x by animateFloatAsState(a.first+(b.first-a.first)*t,spring(.78f,720f),label="sortStart")
    val end by animateFloatAsState(a.last+(b.last-a.last)*t,spring(.78f,720f),label="sortEnd")
    val c=MaterialTheme.colorScheme
    val density=LocalDensity.current
    var width by remember { mutableIntStateOf(0) }
    LaunchedEffect(current,bounds[current],width) {
        val range=bounds[current] ?: return@LaunchedEffect
        scroll.animateScrollTo(((range.first+range.last-width)/2).coerceAtLeast(0))
    }
    Box(modifier.glass().padding(3.dp).onSizeChanged { width=it.width }.horizontalScroll(scroll)) {
        Box(Modifier.offset { IntOffset(x.roundToInt(),0) }.width(with(density){(end-x).coerceAtLeast(0f).toDp()})
            .height(40.dp).background(if(c.night) Color(0xff414148) else Color(0xffe7eaf0),CircleShape))
        Row(Modifier.selectableGroup()) {
            labels.forEachIndexed { i,label ->
                val source=remember { MutableInteractionSource() }
                Box {
                    Row(Modifier.height(40.dp).widthIn(min=56.dp).onGloballyPositioned { coords ->
                        val left=coords.parentLayoutCoordinates?.positionInParent()?.x?.roundToInt() ?: 0
                        bounds[i]=left..(left+coords.size.width)
                    }.pressBounce(source).selectable(current==i,source,null,role=Role.Tab) {
                        if(i==3 && current==3 && period!=null) menu=true else choose(i)
                    }.padding(horizontal=10.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                        Text(label,fontSize=14.sp,fontWeight=FontWeight.SemiBold,maxLines=1,color=c.onSurface)
                        if(i==3 && period!=null) Icon(Icons.Rounded.UnfoldMore,"选择排行榜周期",Modifier.size(16.dp))
                    }
                    if(i==3 && period!=null) ChoiceMenu(menu,{menu=false},periods,period,changePeriod)
                }
            }
        }
    }
}

@Composable fun ChoiceMenu(open:Boolean,close:()->Unit,items:List<String>,selected:Int,choose:(Int)->Unit) {
    DropdownMenu(expanded=open,onDismissRequest=close,shape=GlassCardShape,
        modifier=Modifier.glassBackground(),containerColor=Color.Transparent,tonalElevation=0.dp) {
        items.forEachIndexed { i,label ->
            DropdownMenuItem(text={Text(label,color=MaterialTheme.colorScheme.onSurface)},leadingIcon={
                if(i==selected) Icon(Icons.Rounded.Check,"已选择",tint=MaterialTheme.colorScheme.primary) else Spacer(Modifier.size(24.dp))
            },onClick={close(); choose(i)})
        }
    }
}

@Composable fun Fold(expanded:Boolean,toggle:()->Unit) {
    val color=MaterialTheme.colorScheme.onSurface
    val source=remember { MutableInteractionSource() }
    Box(Modifier.size(SortRowHeight).pressBounce(source).glass().clickable(source,null,role=Role.Button,onClick=toggle)
        .semantics { contentDescription=if(expanded)"收起内容分级" else "展开内容分级" },contentAlignment=Alignment.Center) {
        Canvas(Modifier.size(19.dp,26.dp)) {
            val x=center.x; val y=center.y
            fun line(a:Offset,b:Offset)=drawLine(color,a,b,1.8.dp.toPx(),StrokeCap.Round)
            line(Offset(1f,y),Offset(size.width-1f,y))
            for(sign in listOf(-1,1)) {
                val h=y+sign*size.height*(if(expanded).1f else .36f)
                val base=h+sign*4.dp.toPx()*(if(expanded)1 else -1)
                line(Offset(x,y+sign*size.height*.1f),Offset(x,y+sign*size.height*.36f))
                for(side in listOf(-1,1)) line(Offset(x+side*4.dp.toPx(),base),Offset(x,h))
            }
        }
    }
}

@Composable fun PurityRail(s:Store,options:Options,grant:()->Unit,filter:()->Unit,apply:(Options)->Unit) {
    val c=MaterialTheme.colorScheme
    val chipWidth=with(LocalDensity.current) { maxOf(70.dp,30.sp.toDp()+30.dp) }
    Row(Modifier.fillMaxWidth().padding(top=9.dp).horizontalScroll(rememberScrollState()),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp,Alignment.CenterHorizontally)) {
        listOf("安全","敏感","成人").forEachIndexed { i,label ->
            val bit=4 shr i
            val locked=i!=0 && s.access()==null
            val selected=options.rating and bit!=0 && !locked
            val src=remember { MutableInteractionSource() }
            Row(Modifier.size(chipWidth,TopControlSize).pressBounce(src).glass()
                .then(if(selected) Modifier.background(c.primary.copy(.23f)) else Modifier)
                .selectable(selected,src,null,role=Role.Checkbox) {
                    if(locked) grant() else {
                        val changed=flip(options.rating,bit)
                        if(changed!=options.rating) apply(options.copy(rating=changed))
                    }
                },horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                if(locked) Icon(Icons.Rounded.Lock,"需要授权",Modifier.size(12.dp),c.onSurfaceVariant)
                Text(label,fontSize=14.sp,maxLines=1,fontWeight=FontWeight.SemiBold,color=when {selected->c.onSurface;else->c.onSurfaceVariant})
            }
        }
        Round(Icons.Rounded.FilterList,"筛选方向和类型",click=filter)
    }
}

@Composable fun PageHeader(title:String,back:(()->Unit)?=null,glassTitle:Boolean=false,end:@Composable ()->Unit={Spacer(Modifier.size(TopControlSize))}) {
    Row(Modifier.fillMaxWidth().heightIn(min=PageHeaderHeight),verticalAlignment=Alignment.CenterVertically) {
        if(back!=null) Round(Icons.Rounded.ChevronLeft,"返回",click=back) else Spacer(Modifier.size(TopControlSize))
        val label:@Composable ()->Unit = {
            Text(title,Modifier.semantics { heading() },color=MaterialTheme.colorScheme.onSurface,
                textAlign=androidx.compose.ui.text.style.TextAlign.Center,maxLines=1,
                overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,fontWeight=FontWeight.Bold,
                fontSize=if(glassTitle) topLabel(18.sp,21.dp) else 18.sp)
        }
        if(glassTitle) TopTitlePill(Modifier.shieldTouches(),label)
        else Box(Modifier.weight(1f),contentAlignment=Alignment.Center) { label() }
        end()
    }
}
