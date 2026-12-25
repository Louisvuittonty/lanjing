package io.github.louisvuittonty.lanjing

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelatedTest {
    @Test fun sensitiveAndAdultRailStartsCollapsed() {
        assertFalse(defaultPurityRailExpanded())
    }

    @Test fun upwardSwipeOpensRelatedAtRest() {
        assertTrue(isSimilarSwipe(false,1f,Offset(0f,-100f),72f))
    }

    @Test fun swipeNeedsPredominantlyUpwardTravel() {
        assertFalse(isSimilarSwipe(false,1f,Offset(100f,-100f),72f))
        assertFalse(isSimilarSwipe(false,1f,Offset(0f,-72f),72f))
    }

    @Test fun zoomAndPinchNeverOpenRelated() {
        assertFalse(isSimilarSwipe(true,1f,Offset(0f,-180f),72f))
        assertFalse(isSimilarSwipe(false,1.1f,Offset(0f,-180f),72f))
    }

    @Test fun requestPurityMaskTracksTheSelectedAccessFilter() {
        assertTrue(bitFor("sfw")==4)
        assertTrue(bitFor("sketchy")==2)
        assertTrue(bitFor("nsfw")==1)
        assertTrue(Options(rating=4).request(1,null).contains("purity=100"))
        assertTrue(Options(rating=2).request(1,null).contains("purity=010"))
    }
}
