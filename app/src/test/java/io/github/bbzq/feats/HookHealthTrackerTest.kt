package io.github.bbzq.feats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HookHealthTrackerTest {

    @Before
    fun setUp() {
        HookHealthTracker.reset()
    }

    @Test
    fun withTagSupportsNestingAndCleansUp() {
        assertNull(HookHealthTracker.currentTag())
        HookHealthTracker.withTag("OuterHook") {
            assertEquals("OuterHook", HookHealthTracker.currentTag())
            HookHealthTracker.withTag("InnerHook") {
                assertEquals("InnerHook", HookHealthTracker.currentTag())
                HookHealthTracker.currentStats()?.recordInstallSuccess()
            }
            assertEquals("OuterHook", HookHealthTracker.currentTag())
            HookHealthTracker.currentStats()?.recordInstallSuccess()
        }
        assertNull(HookHealthTracker.currentTag())

        val map = HookHealthTracker.snapshot().associateBy { it.tag }
        assertEquals(1, map["OuterHook"]?.installed)
        assertEquals(1, map["InnerHook"]?.installed)
    }

    @Test
    fun classifiesStatesAndSortsIssuesFirst() {
        HookHealthTracker.withTag("IdleHook") {}
        HookHealthTracker.withTag("PendingHook") {
            HookHealthTracker.currentStats()?.recordInstallSuccess()
        }
        HookHealthTracker.withTag("ActiveHook") {
            HookHealthTracker.currentStats()?.apply {
                recordInstallSuccess()
                recordHit()
                recordHit()
            }
        }
        HookHealthTracker.withTag("PartialInstallHook") {
            HookHealthTracker.currentStats()?.apply {
                recordInstallSuccess()
                recordInstallFailure(NoSuchMethodException("missing"))
            }
        }
        HookHealthTracker.withTag("PartialRuntimeHook") {
            HookHealthTracker.currentStats()?.apply {
                recordInstallSuccess()
                recordHit()
                recordRuntimeError(IllegalStateException("boom"))
            }
        }
        HookHealthTracker.withTag("FailedHook") {
            HookHealthTracker.currentStats()?.recordInstallFailure(ClassNotFoundException("gone"))
        }

        val list = HookHealthTracker.snapshot()
        assertEquals(
            listOf(
                "FailedHook",
                "PartialInstallHook",
                "PartialRuntimeHook",
                "PendingHook",
                "ActiveHook",
                "IdleHook",
            ),
            list.map { it.tag },
        )

        val summary = HookHealthTracker.summarize(list)
        assertEquals(6, summary.total)
        assertEquals(1, summary.active)
        assertEquals(1, summary.pending)
        assertEquals(2, summary.partial)
        assertEquals(1, summary.failed)
        assertEquals(1, summary.idle)
        assertEquals(3, summary.issues)
    }

    @Test
    fun capsAndTruncatesErrorsAndFormatsIssuesOnlyReport() {
        HookHealthTracker.withTag("BrokenHook") {
            val stats = HookHealthTracker.currentStats()!!
            val longMessage = "x".repeat(300)
            repeat(8) {
                stats.recordInstallFailure(RuntimeException(longMessage))
            }
        }
        HookHealthTracker.withTag("HealthyHook") {
            HookHealthTracker.currentStats()?.apply {
                recordInstallSuccess()
                recordHit()
            }
        }

        val snapshots = HookHealthTracker.snapshot()
        val broken = snapshots.first { it.tag == "BrokenHook" }
        assertEquals(5, broken.errors.size)
        assertTrue(broken.errors.all { it.length <= 160 })

        val issuesReport = HookHealthTracker.formatReport(
            snapshots = snapshots,
            issuesOnly = true,
            header = "BBZQ test",
            symbolReport = "symbols ok",
        )
        assertTrue(issuesReport.contains("BrokenHook"))
        assertFalse(issuesReport.contains("HealthyHook"))
        assertTrue(issuesReport.contains("BBZQ test"))
        assertTrue(issuesReport.contains("symbols ok"))
    }

    @Test
    fun jsonRoundTripPreservesSnapshotsAndImportedFallback() {
        HookHealthTracker.withTag("AlphaHook") {
            HookHealthTracker.currentStats()?.apply {
                recordInstallSuccess()
                recordHit()
                recordHit()
            }
        }
        HookHealthTracker.withTag("BetaHook") {
            HookHealthTracker.currentStats()?.recordInstallFailure(IllegalArgumentException("bad sig"))
        }

        val original = HookHealthTracker.snapshot()
        val json = HookHealthTracker.toJson(original)

        HookHealthTracker.reset()
        assertTrue(HookHealthTracker.snapshot().isEmpty())

        HookHealthTracker.importJson(json)
        val restored = HookHealthTracker.snapshot()
        assertEquals(original, restored)
    }
}
