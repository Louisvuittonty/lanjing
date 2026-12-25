package io.github.louisvuittonty.lanjing

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*

// Diameter of a top button and thickness of a horizontal glass capsule.
internal val TopControlSize=46.dp
internal val TopTitleLength=194.dp
internal val TopTitleGap=8.dp
internal val DetailPillLength=106.dp

// Reserve both circles first. Modifier.size respects the remaining width on
// narrow screens; neither the query nor the number of favorites sizes the glass.
@Composable internal fun RowScope.TopTitlePill(interaction:Modifier, content:@Composable ()->Unit) {
    Box(Modifier.weight(1f).padding(horizontal=TopTitleGap),contentAlignment=Alignment.Center) {
        Box(Modifier.size(TopTitleLength,TopControlSize).glass().then(interaction)
            .padding(horizontal=10.dp,vertical=4.dp),contentAlignment=Alignment.Center) { content() }
    }
}

// Bound only the compact toolbar labels, not the app's typography or density.
internal fun Density.topLabelSize(preferred:TextUnit,limit:Dp):TextUnit =
    if(preferred.toDp()>limit) limit.toSp() else preferred

@Composable internal fun topLabel(preferred:TextUnit,limit:Dp) =
    LocalDensity.current.topLabelSize(preferred,limit)
