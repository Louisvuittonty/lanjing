package io.github.louisvuittonty.lanjing

import org.junit.Assert.*
import org.junit.Test

class FrameTest {
    @Test fun originalAndRotatedCanvas() {
        assertEquals(Frame(1200,800,0f,0f),frame(1200,800,1.5f,1f))
        assertEquals(Frame(800,1200,0f,0f),frame(800,1200,2f/3,1f))
    }
    @Test fun watchAspectAndPanBounds() {
        val f=frame(1200,968,396f/484,2f)
        assertEquals(396,f.width)
        assertEquals(484,f.height)
        assertEquals(.5f,f.limitY,.0001f)
        assertEquals(402f,f.limitX*f.width,.001f)
    }
    @Test fun boundsNeverEmptyOrLargerThanSource() {
        for(w in listOf(1,1200,4096)) for(h in listOf(1,36,1024)) for(r in listOf(.44f,1f,2.3f)) {
            val f=frame(w,h,r,8f)
            assertTrue(f.width in 1..w && f.height in 1..h)
            assertTrue(f.limitX>=0f && f.limitY>=0f)
        }
    }
}
