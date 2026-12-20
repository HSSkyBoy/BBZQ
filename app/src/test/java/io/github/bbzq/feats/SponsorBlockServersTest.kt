package io.github.bbzq.feats

import io.github.bbzq.feats.SponsorBlockServerCatalog.CatalogRole
import io.github.bbzq.feats.SponsorBlockServerCatalog.NodeMode
import io.github.bbzq.feats.SponsorBlockServerCatalog.ParsedCatalog
import io.github.bbzq.feats.SponsorBlockServerCatalog.ServerNode
import io.github.bbzq.feats.SponsorBlockServers.NodeHealthState
import io.github.bbzq.feats.SponsorBlockServers.WriteResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SponsorBlockServersTest {

    private var nowMs = 1_000_000L

    private val testCatalog = ParsedCatalog(
        schemaVersion = 4,
        updatedAt = "2026-12-15",
        sourceUrl = SponsorBlockServerCatalog.COMMUNITY_SERVER_CONFIG_URL,
        nodes = listOf(
            ServerNode("https://p1.example.com", CatalogRole.PRIMARY, NodeMode.READ_WRITE, "SG", "All"),
            ServerNode("https://m1.example.com", CatalogRole.MIRROR, NodeMode.UPSTREAM_FIRST, "TW", "All"),
            ServerNode("https://ro.example.com", CatalogRole.MIRROR, NodeMode.READ_ONLY, "HK", "IPv4"),
            ServerNode("https://unk.example.com", CatalogRole.MIRROR, NodeMode.UNKNOWN, "CN", "IPv4"),
        ),
    )

    @Before
    fun setUp() {
        nowMs = 1_000_000L
        SponsorBlockServers.clock = { nowMs }
        SponsorBlockServers.randomSource = { 0.5 } // jitter factor = 1.0
        SponsorBlockServers.setCatalogForTest(testCatalog)
    }

    @After
    fun tearDown() {
        SponsorBlockServers.clock = System::currentTimeMillis
        SponsorBlockServers.randomSource = Math::random
        SponsorBlockServers.setCatalogForTest(SponsorBlockServerCatalog.builtinFallbackCatalog())
    }

    @Test
    fun backoffAndGradualRecoveryRequireTwoSpacedSuccesses() {
        assertEquals(
            listOf("https://p1.example.com", "https://m1.example.com", "https://ro.example.com", "https://unk.example.com"),
            SponsorBlockServers.readOrder(nowMs),
        )

        // Primary fails -> 15m backoff and active switches to m1
        SponsorBlockServers.markFailure("https://p1.example.com", now = nowMs, switchActiveNode = true)
        assertEquals("https://m1.example.com", SponsorBlockServers.getRouterStatus(nowMs).activeAddress)
        assertEquals(
            NodeHealthState.OPEN,
            SponsorBlockServers.getRouterStatus(nowMs).nodes.first { it.node.url == "https://p1.example.com" }.state,
        )
        assertEquals("https://m1.example.com", SponsorBlockServers.readOrder(nowMs).first())

        // After 15m, p1 becomes due for a recovery probe (prioritized before active m1)
        nowMs += 15 * 60_000L
        assertEquals(
            NodeHealthState.RECOVERING,
            SponsorBlockServers.getRouterStatus(nowMs).nodes.first { it.node.url == "https://p1.example.com" }.state,
        )
        assertEquals("https://p1.example.com", SponsorBlockServers.readOrder(nowMs).first())

        // First probe succeeds -> still recovering, waits 5m before second probe, active stays m1
        SponsorBlockServers.markSuccess("https://p1.example.com", now = nowMs)
        assertEquals("https://m1.example.com", SponsorBlockServers.getRouterStatus(nowMs).activeAddress)
        assertEquals("https://m1.example.com", SponsorBlockServers.readOrder(nowMs).first())

        // Calling markSuccess again immediately does not count twice
        SponsorBlockServers.markSuccess("https://p1.example.com", now = nowMs + 60_000L)
        assertEquals("https://m1.example.com", SponsorBlockServers.getRouterStatus(nowMs + 60_000L).activeAddress)

        // After 5m, second probe is due and promotes p1 back to active
        nowMs += 5 * 60_000L
        assertEquals("https://p1.example.com", SponsorBlockServers.readOrder(nowMs).first())
        SponsorBlockServers.markSuccess("https://p1.example.com", now = nowMs)
        assertEquals("https://p1.example.com", SponsorBlockServers.getRouterStatus(nowMs).activeAddress)
        assertEquals(
            NodeHealthState.ACTIVE,
            SponsorBlockServers.getRouterStatus(nowMs).nodes.first { it.node.url == "https://p1.example.com" }.state,
        )
    }

    @Test
    fun writeOrderExcludesReadOnlyAndPrioritizesPrimaryThenWritableMirror() {
        assertEquals(
            listOf("https://p1.example.com", "https://m1.example.com", "https://unk.example.com"),
            SponsorBlockServers.writeOrder(nowMs),
        )

        // If primary is open, healthy writable mirror goes first and open primary falls to end
        SponsorBlockServers.markFailure("https://p1.example.com", now = nowMs, switchActiveNode = true)
        assertEquals(
            listOf("https://m1.example.com", "https://unk.example.com", "https://p1.example.com"),
            SponsorBlockServers.writeOrder(nowMs),
        )
    }

    @Test
    fun retryableHashResponseRejectsServerErrorsAndCorrupt200ButAccepts404AndJsonArray() {
        assertTrue(SponsorBlockServers.isRetryableHashResponse(WriteResponse("https://p1.example.com", 502, "bad gateway")))
        assertTrue(SponsorBlockServers.isRetryableHashResponse(WriteResponse("https://p1.example.com", 408, "timeout")))
        assertTrue(SponsorBlockServers.isRetryableHashResponse(WriteResponse("https://p1.example.com", 200, "<html>blocked</html>")))

        assertFalse(SponsorBlockServers.isRetryableHashResponse(WriteResponse("https://p1.example.com", 404, "Not Found")))
        assertFalse(SponsorBlockServers.isRetryableHashResponse(WriteResponse("https://p1.example.com", 200, "[]")))
        assertFalse(
            SponsorBlockServers.isRetryableHashResponse(
                WriteResponse("https://p1.example.com", 200, """[{"videoID":"BV1xx","segments":[]}]"""),
            ),
        )
    }

    @Test
    fun setPreferredPrimarySwitchesActiveNodeAndResetsOnAuto() {
        SponsorBlockServers.setPreferredPrimary("https://m1.example.com")
        assertEquals("https://m1.example.com", SponsorBlockServers.getRouterStatus(nowMs).activeAddress)
        assertEquals("https://m1.example.com", SponsorBlockServers.readOrder(nowMs).first())

        SponsorBlockServers.setPreferredPrimary("")
        assertEquals("https://p1.example.com", SponsorBlockServers.getRouterStatus(nowMs).activeAddress)
        assertEquals("https://p1.example.com", SponsorBlockServers.readOrder(nowMs).first())
    }
}
