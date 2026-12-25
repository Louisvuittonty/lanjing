package io.github.louisvuittonty.lanjing
import org.junit.Assert.*
import org.junit.Test
class ClientTest {
    @Test fun defaultsArePublic() {
        assertEquals("search?categories=111&purity=100&sorting=date_added&order=desc&page=1", Options().request(1,null))
    }
    @Test fun exactOperators() {
        val r=Options(q=" +sea &blue# ",sort=3,ratio=1,minimum=2).request(1,null)
        assertTrue(r.endsWith("&q=%2Bsea%20%26blue%23&topRange=1M&ratios=portrait&atleast=1080x1920"))
    }
    @Test fun masksStayNonempty() {
        for(m in 1..7) for(b in listOf(1,2,4)) assertEquals(if(m==b) m else m xor b,flip(m,b))
        assertEquals(0,bitFor("unknown"))
        assertTrue(runCatching { Options(rating=0).request(1,null) }.isFailure)
    }
    @Test fun paging() {
        val o=Options(sort=0,asc=true)
        assertTrue(o.request(2,"a0b1c2").contains("order=desc&page=2&seed=a0b1c2"))
        assertTrue(runCatching { o.request(2,"bad") }.isFailure)
    }
    @Test fun cdnRestrictions() {
        val host="th.wallhaven.cc"
        assertTrue(validImage("https://$host/lg/ab/abcdef.jpg",host))
        for(bad in listOf("http://$host/x","https://$host.example.com/x","https://user@$host/x","https://$host:123/x")) assertFalse(validImage(bad,host))
    }
}
