package io.github.bbzq.feats.hook.ad

import io.github.bbzq.ModuleSettings
import io.github.bbzq.SkipVideoAdMode
import io.github.bbzq.feats.BilibiliSponsorBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SponsorBlockSkipPlannerTest {

    private fun segment(
        uuid: String,
        start: Float,
        end: Float,
        category: String = "sponsor",
        actionType: String = BilibiliSponsorBlock.ACTION_SKIP,
        videoDuration: Int = 300,
    ) = BilibiliSponsorBlock.Segment(
        segment = floatArrayOf(start, end),
        cid = "1001",
        uuid = uuid,
        category = category,
        actionType = actionType,
        videoDuration = videoDuration,
        locked = 0,
        votes = 2,
    )

    @Test
    fun mergeAutoSkipChainMergesOverlappingAndAdjacentWithoutBridgingNormalContent() {
        val s1 = segment("u1", 10f, 20f, "sponsor")
        val s2 = segment("u2", 18f, 30f, "selfpromo") // overlaps s1
        val s3 = segment("u3", 30.4f, 40f, "interaction") // within 500ms tolerance
        val s4 = segment("u4", 42f, 50f, "sponsor") // 2s gap -> must NOT merge

        val plan = SponsorBlockSkipPlanner.mergeAutoSkipChain(s1, listOf(s1, s2, s3, s4))
        assertEquals(10_000L, plan.startMs)
        assertEquals(40_000L, plan.endMs)
        assertEquals(listOf("u1", "u2", "u3"), plan.members.map { it.uuid })
    }

    @Test
    fun durationCompatibilityAndMinimumDurationChecks() {
        val shortSponsor = segment("short", 10f, 10.6f, "sponsor", videoDuration = 120)
        assertFalse(SponsorBlockSkipPlanner.meetsMinimumDuration(shortSponsor, 1.0))
        assertTrue(SponsorBlockSkipPlanner.meetsMinimumDuration(shortSponsor, 0.5))
        assertTrue(SponsorBlockSkipPlanner.isDurationCompatible(shortSponsor, 121_500L))
        assertFalse(SponsorBlockSkipPlanner.isDurationCompatible(shortSponsor, 130_000L))

        val poi = segment("poi1", 65f, 65f, "poi_highlight", actionType = BilibiliSponsorBlock.ACTION_POI, videoDuration = 0)
        assertTrue(SponsorBlockSkipPlanner.meetsMinimumDuration(poi, 1.0))
        assertTrue(SponsorBlockSkipPlanner.isDurationCompatible(poi, 180_000L))
    }

    @Test
    fun findPendingPoiHighlightRespectsModeTriggeredDownvotedAndPosition() {
        val poi1 = segment("poi-manual", 40f, 40f, "poi_highlight", actionType = BilibiliSponsorBlock.ACTION_POI)
        val poi2 = segment("poi-auto", 90f, 90f, "poi_highlight", actionType = BilibiliSponsorBlock.ACTION_POI)
        val modes = mapOf("poi_highlight" to SkipVideoAdMode.MANUAL_SKIP)

        // Selects latest upcoming POI when multiple exist
        val pending = SponsorBlockSkipPlanner.findPendingPoiHighlight(
            segments = listOf(poi1, poi2),
            positionMs = 5_000L,
            videoDurationMs = 300_000L,
            modes = modes,
            triggeredIds = emptySet(),
        )
        assertNotNull(pending)
        assertEquals("poi-auto", pending!!.segment.uuid)
        assertEquals(90_000L, pending.targetMs)
        assertEquals(SkipVideoAdMode.MANUAL_SKIP, pending.mode)

        // Skips downvoted and already-triggered POIs
        val next = SponsorBlockSkipPlanner.findPendingPoiHighlight(
            segments = listOf(poi1, poi2),
            positionMs = 5_000L,
            videoDurationMs = 300_000L,
            modes = modes,
            triggeredIds = setOf("poi-manual"),
            isDownvoted = { it == "poi-auto" },
        )
        assertNull(next)

        // Ignores POIs already behind playback position
        val passed = SponsorBlockSkipPlanner.findPendingPoiHighlight(
            segments = listOf(poi1),
            positionMs = 40_000L,
            videoDurationMs = 300_000L,
            modes = modes,
            triggeredIds = emptySet(),
        )
        assertNull(passed)

        // Ignores SHOW_IN_BAR mode
        val barOnly = SponsorBlockSkipPlanner.findPendingPoiHighlight(
            segments = listOf(poi1),
            positionMs = 0L,
            videoDurationMs = 300_000L,
            modes = mapOf("poi_highlight" to SkipVideoAdMode.SHOW_IN_BAR),
            triggeredIds = emptySet(),
        )
        assertNull(barOnly)
    }

    @Test
    fun mapsAigcSubcategoriesToGroupKeyAndPreservesLabels() {
        assertEquals("aigc", ModuleSettings.sponsorBlockCategoryRecordKey("aigc_voiceover"))
        assertEquals("aigc", ModuleSettings.sponsorBlockCategoryRecordKey("aicg_video"))
        assertEquals("sponsor", ModuleSettings.sponsorBlockCategoryRecordKey("sponsor"))
        assertEquals("aigc", ModuleSettings.sponsorBlockCategoryFor("aigc_full")?.key)
        assertTrue(ModuleSettings.sponsorBlockCategoryLabel(null, "aigc_voiceover").contains("AI"))
    }
}
