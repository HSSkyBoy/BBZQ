package io.github.bbzq.feats.hook.network

import io.github.bbzq.feats.ResolverRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SeaBangumiSessionTest {
    @Test
    fun episodeForAidReturnsRecordedMeta() {
        val aid = 999_001_149L
        val epId = 888_001_149L
        val cid = 777_001_149L
        val seasonId = 666_001_149L

        SeaBangumiSession.recordEpisode(
            epId = epId,
            seasonId = seasonId,
            aid = aid,
            cid = cid,
            region = ResolverRegion.HK,
        )

        val found = SeaBangumiSession.episodeForAid(aid)
        assertNotNull(found)
        assertEquals(epId, found?.epId)
        assertEquals(cid, found?.cid)
        assertEquals(seasonId, found?.seasonId)
        assertEquals(ResolverRegion.HK, found?.region)
        assertNull(SeaBangumiSession.episodeForAid(0L))
    }

    @Test
    fun recordUpdatesAidIndex() {
        val aid = 999_002_149L
        val epId = 888_002_149L
        val cid = 777_002_149L
        val seasonId = 666_002_149L

        SeaBangumiSession.record(
            epId = epId,
            cid = cid,
            region = ResolverRegion.TW,
            seasonId = seasonId,
            aid = aid,
        )

        val found = SeaBangumiSession.episodeForAid(aid)
        assertNotNull(found)
        assertEquals(epId, found?.epId)
        assertEquals(ResolverRegion.TW, found?.region)
    }
}
