package io.github.louisvuittonty.lanjing

import androidx.compose.ui.unit.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TopControlsTest {
    @Test fun sharedTitleLeavesBothCircleSlotsOnPhones() {
        // TopTitlePill lives in the remaining width of the header row.
        fun titleWidth(screen:Dp):Dp {
            val free=screen-32.dp-(TopControlSize+TopTitleGap)*2
            return minOf(TopTitleLength,free)
        }
        assertEquals(46.dp,TopControlSize)
        assertEquals(194.dp,titleWidth(411.dp))
        assertEquals(194.dp,titleWidth(360.dp))
        assertEquals(180.dp,titleWidth(320.dp))
        assertTrue(DetailPillLength>=TopControlSize*2)
    }

    @Test fun twoFavoriteLinesKeepVerticalBreathingRoom() {
        for(scale in listOf(.85f,1f,1.15f,1.5f,2f)) with(Density(2.1875f,scale)) {
            val title=topLabelSize(20.sp,21.dp).toDp()
            val count=topLabelSize(15.sp,16.dp).toDp()
            assertTrue(TopControlSize-title-count>=8.dp)
        }
    }

    @Test fun compactTextKeepsNormalScaleAndBoundsOversizedType() {
        with(Density(2f,1f)) { assertEquals(17.sp,topLabelSize(17.sp,18.dp)) }
        with(Density(2f,2f)) {
            assertEquals(18f,topLabelSize(17.sp,18.dp).toDp().value,.1f)
            assertEquals(13f,topLabelSize(12.sp,13.dp).toDp().value,.1f)
        }
    }
}
