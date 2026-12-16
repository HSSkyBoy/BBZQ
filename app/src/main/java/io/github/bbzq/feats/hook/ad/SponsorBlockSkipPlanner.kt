package io.github.bbzq.feats.hook.ad

import io.github.bbzq.ModuleSettings
import io.github.bbzq.SkipVideoAdMode
import io.github.bbzq.feats.BilibiliSponsorBlock
import kotlin.math.abs

/**
 * 空降助手跳過規劃器，參考 `BilibiliSponsorBlock/plugin` 的 `skipRules/planner.ts` 與 `skipRules/engine.ts`：
 *
 * - 重疊或緊鄰的自動跳過片段合併為單次跳轉（絕不跨越正常內容間隙）；
 * - 過濾被使用者本地倒讚、時長低於下限或影片總長不匹配的片段；
 * - 支援 `poi_highlight`（精彩片段 / 高光）的一次性跳轉或手動提示決策。
 */
internal object SponsorBlockSkipPlanner {
    const val DEFAULT_ADJACENT_TOLERANCE_MS = 500L
    const val DEFAULT_DURATION_MISMATCH_TOLERANCE_MS = 2_000L
    const val POI_AHEAD_MARGIN_MS = 1_500L

    data class MergedSkipPlan(
        val members: List<BilibiliSponsorBlock.Segment>,
        val startMs: Long,
        val endMs: Long,
    ) {
        val primary: BilibiliSponsorBlock.Segment get() = members.first()
    }

    data class PoiAction(
        val segment: BilibiliSponsorBlock.Segment,
        val targetMs: Long,
        val mode: SkipVideoAdMode,
    )

    fun isDurationCompatible(
        segment: BilibiliSponsorBlock.Segment,
        videoDurationMs: Long,
        toleranceMs: Long = DEFAULT_DURATION_MISMATCH_TOLERANCE_MS,
    ): Boolean {
        if (segment.videoDuration <= 0 || videoDurationMs <= 0L) return true
        return abs(segment.videoDuration * 1000L - videoDurationMs) <= toleranceMs
    }

    fun meetsMinimumDuration(
        segment: BilibiliSponsorBlock.Segment,
        minimumSkipDurationSec: Double,
    ): Boolean {
        if (segment.actionType.equals(BilibiliSponsorBlock.ACTION_POI, ignoreCase = true)) return true
        val durationSec = (segment.end - segment.start).toDouble()
        if (durationSec <= 0.0) return false
        return minimumSkipDurationSec <= 0.0 || durationSec >= minimumSkipDurationSec
    }

    /**
     * 參考 `BilibiliSponsorBlock/plugin` `mergeSeek`：
     * 從命中的自動跳過片段起，合併所有重疊或緊鄰（間隙 <= [adjacentToleranceMs]）的授權自動跳過片段。
     */
    fun mergeAutoSkipChain(
        start: BilibiliSponsorBlock.Segment,
        candidates: List<BilibiliSponsorBlock.Segment>,
        adjacentToleranceMs: Long = DEFAULT_ADJACENT_TOLERANCE_MS,
    ): MergedSkipPlan {
        val startMs = (start.start * 1000f).toLong()
        var mergedEndMs = (start.end * 1000f).toLong()
        val members = linkedMapOf(segmentIdentity(start) to start)

        var changed = true
        while (changed) {
            changed = false
            for (candidate in candidates) {
                val id = segmentIdentity(candidate)
                if (id in members) continue
                val candStartMs = (candidate.start * 1000f).toLong()
                val candEndMs = (candidate.end * 1000f).toLong()
                if (candEndMs <= candStartMs) continue
                if (candStartMs <= mergedEndMs + adjacentToleranceMs && candEndMs > startMs) {
                    members[id] = candidate
                    if (candEndMs > mergedEndMs) {
                        mergedEndMs = candEndMs
                        changed = true
                    }
                }
            }
        }

        val ordered = members.values.sortedWith(compareBy<BilibiliSponsorBlock.Segment>({ it.start }, { it.uuid }))
        return MergedSkipPlan(
            members = ordered,
            startMs = ordered.minOf { (it.start * 1000f).toLong() },
            endMs = mergedEndMs,
        )
    }

    /**
     * 找出尚未觸發、且位於目前播放位置之後的精彩片段（`poi`）。
     * 參考 `bsb-plugin` `engine.ts`：高光點獨立於區間合併，自動跳轉優先於手動提示。
     */
    fun findPendingPoiHighlight(
        segments: List<BilibiliSponsorBlock.Segment>,
        positionMs: Long,
        videoDurationMs: Long,
        modes: Map<String, SkipVideoAdMode>,
        triggeredIds: Set<String>,
        isDownvoted: (String) -> Boolean = { false },
    ): PoiAction? {
        val candidates = segments
            .asSequence()
            .filter { it.actionType.equals(BilibiliSponsorBlock.ACTION_POI, ignoreCase = true) }
            .filter { !isDownvoted(it.uuid) }
            .filter { isDurationCompatible(it, videoDurationMs) }
            .filter { segmentIdentity(it) !in triggeredIds }
            .mapNotNull { segment ->
                val modeKey = ModuleSettings.sponsorBlockCategoryRecordKey(segment.category)
                val mode = modes[modeKey] ?: SkipVideoAdMode.IGNORE
                if (mode != SkipVideoAdMode.AUTO_SKIP && mode != SkipVideoAdMode.MANUAL_SKIP) return@mapNotNull null
                val targetMs = (segment.start * 1000f).toLong()
                if (targetMs <= positionMs + POI_AHEAD_MARGIN_MS) return@mapNotNull null
                if (videoDurationMs > 0L && targetMs >= videoDurationMs) return@mapNotNull null
                PoiAction(segment = segment, targetMs = targetMs, mode = mode)
            }
            .sortedByDescending { it.targetMs }
            .toList()

        return candidates.firstOrNull { it.mode == SkipVideoAdMode.AUTO_SKIP }
            ?: candidates.firstOrNull { it.mode == SkipVideoAdMode.MANUAL_SKIP }
    }

    fun segmentIdentity(segment: BilibiliSponsorBlock.Segment): String =
        segment.uuid.ifBlank { "${segment.category}:${segment.actionType}:${segment.start}:${segment.end}" }
}
