package io.github.louisvuittonty.lanjing

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelatedTest {
    @Test fun sensitiveAndAdultRailStartsCollapsed() {
        assertFalse(defaultPurityRailExpanded())
    }

    @Test fun relatedCardsPeekAboveGestureArea() {
        assertEquals(86.dp, relatedPeek(780.dp,24.dp))
        assertEquals(62.dp, relatedPeek(780.dp,0.dp))
    }

    @Test fun compactViewportPreservesMostOfThePhoto() {
        assertEquals(46.dp, relatedPeek(200.dp,48.dp))
    }

    @Test fun relatedProgressTracksDragAndClampsAtTheEnds() {
        assertEquals(0f, relatedProgress(-20,500),0f)
        assertEquals(.5f, relatedProgress(250,500),0f)
        assertEquals(1f, relatedProgress(800,500),0f)
        assertEquals(0f, relatedProgress(0,0),0f)
    }

    @Test fun requestPurityMaskTracksTheSelectedAccessFilter() {
        assertTrue(bitFor("sfw")==4)
        assertTrue(bitFor("sketchy")==2)
        assertTrue(bitFor("nsfw")==1)
        assertTrue(Options(rating=4).request(1,null).contains("purity=100"))
        assertTrue(Options(rating=2).request(1,null).contains("purity=010"))
    }
}
