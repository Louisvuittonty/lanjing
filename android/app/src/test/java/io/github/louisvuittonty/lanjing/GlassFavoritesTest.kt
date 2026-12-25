package io.github.louisvuittonty.lanjing

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class GlassFavoritesTest {
    @Test fun sharedGlassUsesThemeRgbAndButtonOpacityStops() {
        for(surface in listOf(Color.White,Color(0xFF1C1C1E))) {
            val stops=glassStops(surface)
            assertEquals(listOf(.97f,.76f,.90f).map { surface.copy(alpha=it) },stops)
        }
    }

    @Test fun measuredFavoritesProgressChangesOnlyFirstRowClearance() {
        val density=Density(2f)
        fun padding(heightPx:Int)=immersiveGridPadding(WindowInsets(top=64),WindowInsets(bottom=56),
            density,with(density) { heightPx.toDp() },true)
        val title=padding(100)
        val withProgress=padding(196)
        assertEquals(98.dp,title.calculateTopPadding())
        assertEquals(146.dp,withProgress.calculateTopPadding())
        assertEquals(100.dp,withProgress.calculateBottomPadding())
        assertEquals(title.calculateBottomPadding(),withProgress.calculateBottomPadding())
    }
}
