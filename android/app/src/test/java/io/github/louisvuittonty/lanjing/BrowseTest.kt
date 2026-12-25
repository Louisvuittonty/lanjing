package io.github.louisvuittonty.lanjing

import org.junit.Assert.*
import org.junit.Test

class BrowseTest {
    @Test fun homeSortMapping() {
        listOf("random","date_added","hot","toplist","favorites","views").forEachIndexed { i,sort->
            val r=Options(sort=i,period=2).request(1,null)
            assertTrue(r.contains("sorting=$sort&"))
            assertEquals(i==3,r.contains("topRange=1w"))
        }
    }
    @Test fun rangesMatchEachMenuItem() {
        listOf("1d","3d","1w","1M","3M","6M","1y").forEachIndexed { i,range->
            assertTrue(Options(sort=3,period=i).request(1,null).endsWith("topRange=$range"))
        }
    }
    @Test fun historyIsTrimmedUniqueAndBounded() {
        val queries=recentQueries(listOf("earth","moon","moon")+(1..16).map { it.toString() }," moon ")
        assertEquals(12,queries.size)
        assertEquals(listOf("moon","earth","1"),queries.take(3))
        assertEquals(queries,queries.distinct())
    }
    @Test fun queryCannotOverridePurity() {
        val path=Options(q="like:abcdef&purity=001",category=5,ratio=4).request(1,null)
        assertTrue(path.contains("categories=101&purity=100&"))
        assertTrue(path.contains("q=like%3Aabcdef%26purity%3D001&ratios=21x9"))
    }
}
