package io.github.louisvuittonty.lanjing

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class ImmersiveGridTest {
    private val density=Density(2f)
    private val status=WindowInsets(top=48)
    private val navigation=WindowInsets(bottom=40)

    @Test fun searchGridReservesSpaceForFixedHeaderAndDock() {
        val padding=immersiveGridPadding(status,navigation,density,PageHeaderHeight,true)
        assertEquals(90.dp,padding.calculateTopPadding())
        assertEquals(92.dp,padding.calculateBottomPadding())
    }

    @Test fun expandedControlsAndHiddenDockUseTheirOwnInsets() {
        val padding=immersiveGridPadding(status,navigation,density,99.dp,false)
        assertEquals(139.dp,padding.calculateTopPadding())
        assertEquals(32.dp,padding.calculateBottomPadding())
    }
}
