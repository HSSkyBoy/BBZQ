package io.github.bbzq.feats.hook.ad

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.bbzq.ModuleSettings
import io.github.bbzq.R
import io.github.bbzq.localizedLabel
import io.github.bbzq.SponsorBlockCategory
import io.github.bbzq.feats.BilibiliSponsorBlock
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * 空降助手片段提交。一次可提交多個片段，送出前依服務端
 * （BilibiliSponsorBlock SponsorBlockServer fork）的校驗規則先行檢查：
 *
 * - skip / mute：0 ≤ start < end ≤ 時長；sponsor 跳過至少 1 秒（minimumSkipDuration）
 * - poi：start == end 且 ≥ 2 秒（poiMinimumStartTime）
 * - full：固定 [0, 0]
 * - 片段（不含 padding）合併後不得超過影片時長的 80%（exceedsSubmissionCoverage）
 *
 * BBZQ 不做靜音，因此一般分類不提供 mute；驚嚇片段在服務端只允許 mute，提交時照送 mute，
 * 播放時由 BBZQ 直接跳過。
 */
internal object SponsorBlockSubmitDialog {
    private const val MIN_POI_START_SEC = 2.0
    private const val MAX_COVERAGE_RATIO = 0.8
    private const val DUPLICATE_OVERLAP_RATIO = 0.8
    private const val CATEGORY_PADDING = "padding"
    private const val CATEGORY_JUMPSCARE = "jumpscare"

    private class Draft(var category: SponsorBlockCategory, var action: String, var start: String, var end: String)

    /** 未送出的草稿，依影片（bvid + cid）保存，直到本次宿主進程結束。 */
    private val drafts = ConcurrentHashMap<String, MutableList<Draft>>()
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    /** BBZQ 提供的提交動作：跳過、整段標籤、精彩時刻；驚嚇片段只有服務端要求的 mute。 */
    private fun submittableActions(category: SponsorBlockCategory): List<String> =
        if (category.key == CATEGORY_JUMPSCARE) {
            listOf(BilibiliSponsorBlock.ACTION_MUTE)
        } else {
            category.actions.filter { it != BilibiliSponsorBlock.ACTION_MUTE }
        }

    /** `aigc` 在服務端屬分類組（需具體子類 `aigc_*`），提交清單不直接送組鍵。 */
    private val submittableCategories: List<SponsorBlockCategory>
        get() = ModuleSettings.skipVideoAdCategories.filter { it.key != "aigc" && submittableActions(it).isNotEmpty() }

    /** [res] 為可解析模組資源的 Context（宿主內為 moduleContext），用於三語文字。 */
    fun show(activity: Activity, res: Context, prefs: SharedPreferences, log: (String, Throwable?) -> Unit) {
        val snapshot = SkipVideoAdState.lastPlayback
        if (snapshot == null) {
            Toast.makeText(activity, res.getString(R.string.sb_need_playback), Toast.LENGTH_SHORT).show()
            return
        }
        val identity = snapshot.identity
        val durationSec = snapshot.durationMs.takeIf { it > 0L }?.div(1000.0)
        val userId = ModuleSettings.resolveSponsorBlockUserId(prefs, activity.applicationContext)
        val videoDrafts = drafts.getOrPut(identity.key) { mutableListOf() }
        if (videoDrafts.isEmpty()) videoDrafts += newDraft(snapshot.positionMs)

        // 背景取得現有片段，用於重複提示；取不到不影響提交。
        val existingRef = AtomicReference<List<BilibiliSponsorBlock.Segment>>(emptyList())
        Thread({
            val fetched = runCatching { BilibiliSponsorBlock.fetchVideoSegments(identity.bvid).segments }.getOrNull()
            if (fetched != null) existingRef.set(fetched.filter { it.cid.isBlank() || it.cid == identity.cid })
        }, "bbzq-sb-existing").apply {
            isDaemon = true
            start()
        }

        val rows = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun rebuild() {
            rows.removeAllViews()
            videoDrafts.forEachIndexed { index, draft ->
                rows.addView(draftRow(activity, res, index, draft, onChanged = ::rebuild) {
                    videoDrafts.remove(draft)
                    rebuild()
                })
            }
        }
        rebuild()

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), 0)
            addView(TextView(activity).apply {
                text = buildString {
                    append(identity.bvid).append(" · cid ").append(identity.cid)
                    if (durationSec != null) append(" · ").append(res.getString(R.string.sb_submit_duration, formatTime(snapshot.durationMs)))
                }
                textSize = 13f
            })
            if (ModuleSettings.checkSponsorBlockUserId(userId) == ModuleSettings.SponsorBlockUserIdCheck.BELOW_SERVER_MINIMUM) {
                addView(note(activity, res.getString(R.string.sb_submit_short_id, ModuleSettings.SPONSOR_BLOCK_SERVER_MIN_USER_ID_LENGTH)))
            }
            addView(rows)
            addView(Button(activity).apply {
                text = res.getString(R.string.sb_add_segment)
                isAllCaps = false
                setOnClickListener {
                    videoDrafts += newDraft(SkipVideoAdState.lastPlayback?.positionMs ?: 0L)
                    rebuild()
                }
            })
            addView(note(activity, res.getString(R.string.sb_submit_note)))
        }

        val dialog = AlertDialog.Builder(activity)
            .setTitle(res.getString(R.string.sb_submit_title))
            .setView(ScrollView(activity).apply { addView(content) })
            .setNegativeButton(res.getString(R.string.sb_close), null)
            .setPositiveButton(res.getString(R.string.sb_submit), null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { button ->
                val parsed = validate(res, videoDrafts, durationSec)
                parsed.error?.let {
                    Toast.makeText(activity, it, Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val segments = parsed.segments
                val confirmations = buildList {
                    if (ModuleSettings.checkSponsorBlockUserId(userId) == ModuleSettings.SponsorBlockUserIdCheck.BELOW_SERVER_MINIMUM) {
                        add(res.getString(R.string.sb_confirm_short_id, ModuleSettings.SPONSOR_BLOCK_SERVER_MIN_USER_ID_LENGTH))
                    }
                    duplicateOf(res, segments, existingRef.get())?.let { add(it) }
                }
                val send = {
                    button.isEnabled = false
                    submitAsync(activity, res, prefs, identity, durationSec ?: 0.0, userId, segments, log) { success ->
                        if (success) {
                            drafts.remove(identity.key)
                            dialog.dismiss()
                        } else {
                            button.isEnabled = true
                        }
                    }
                }
                if (confirmations.isEmpty()) {
                    send()
                } else {
                    AlertDialog.Builder(activity)
                        .setTitle(res.getString(R.string.sb_confirm_title))
                        .setMessage(confirmations.joinToString("\n\n"))
                        .setNegativeButton(res.getString(R.string.dialog_cancel), null)
                        .setPositiveButton(res.getString(R.string.sb_confirm_anyway)) { _, _ -> send() }
                        .show()
                }
            }
        }
        dialog.show()
    }

    private fun newDraft(positionMs: Long): Draft {
        val category = submittableCategories.first()
        val time = formatTime(positionMs)
        return Draft(category, submittableActions(category).first(), time, time)
    }

    private fun draftRow(
        activity: Activity,
        res: Context,
        index: Int,
        draft: Draft,
        onChanged: () -> Unit,
        onRemove: () -> Unit,
    ) = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(activity, 12), 0, 0)
        addView(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(activity).apply {
                text = res.getString(R.string.sb_segment_n, index + 1)
                setTypeface(typeface, Typeface.BOLD)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(smallButton(activity, res.getString(R.string.sb_delete)) { onRemove() })
        })
        addView(smallButton(activity, res.getString(R.string.sb_category_fmt, draft.category.localizedLabel(res))) {
            val categories = submittableCategories
            AlertDialog.Builder(activity)
                .setTitle(res.getString(R.string.sb_choose_category))
                .setItems(categories.map { it.localizedLabel(res) }.toTypedArray()) { _, which ->
                    draft.category = categories[which]
                    if (draft.action !in submittableActions(draft.category)) {
                        draft.action = submittableActions(draft.category).first()
                    }
                    onChanged()
                }
                .show()
        })
        val actions = submittableActions(draft.category)
        if (actions.size > 1) {
            addView(smallButton(activity, res.getString(R.string.sb_action_fmt, SponsorBlockSegmentListDialog.actionLabel(res, draft.action))) {
                draft.action = actions[(actions.indexOf(draft.action) + 1) % actions.size]
                onChanged()
            })
        }
        when (draft.action) {
            BilibiliSponsorBlock.ACTION_FULL -> addView(note(activity, res.getString(R.string.sb_full_note)))
            BilibiliSponsorBlock.ACTION_POI -> addView(timeRow(activity, res, res.getString(R.string.sb_time_point), draft.start) { draft.start = it })
            else -> {
                addView(timeRow(activity, res, res.getString(R.string.sb_start), draft.start) { draft.start = it })
                addView(timeRow(activity, res, res.getString(R.string.sb_end), draft.end) { draft.end = it })
            }
        }
    }

    private class Validation(val segments: List<BilibiliSponsorBlock.NewSegment>, val error: String?)

    private fun validate(res: Context, drafts: List<Draft>, durationSec: Double?): Validation {
        if (drafts.isEmpty()) return Validation(emptyList(), res.getString(R.string.sb_err_no_segments))
        val segments = mutableListOf<BilibiliSponsorBlock.NewSegment>()
        drafts.forEachIndexed { index, draft ->
            val label = res.getString(R.string.sb_segment_n, index + 1)
            val segment = when (draft.action) {
                BilibiliSponsorBlock.ACTION_FULL -> BilibiliSponsorBlock.NewSegment(0.0, 0.0, draft.category.key, draft.action)
                BilibiliSponsorBlock.ACTION_POI -> {
                    val time = parseTime(draft.start) ?: return Validation(emptyList(), res.getString(R.string.sb_err_time_format, label))
                    if (time < MIN_POI_START_SEC) return Validation(emptyList(), res.getString(R.string.sb_err_poi_early, label, MIN_POI_START_SEC.toInt()))
                    if (durationSec != null && time > durationSec) return Validation(emptyList(), res.getString(R.string.sb_err_exceeds, label))
                    BilibiliSponsorBlock.NewSegment(time, time, draft.category.key, draft.action)
                }
                else -> {
                    val start = parseTime(draft.start) ?: return Validation(emptyList(), res.getString(R.string.sb_err_start_format, label))
                    val end = parseTime(draft.end) ?: return Validation(emptyList(), res.getString(R.string.sb_err_end_format, label))
                    if (end <= start) return Validation(emptyList(), res.getString(R.string.sb_err_end_before_start, label))
                    if (durationSec != null && end > durationSec) return Validation(emptyList(), res.getString(R.string.sb_err_exceeds, label))
                    val minimum = draft.category.minimumSkipDurationSec
                    if (draft.action == BilibiliSponsorBlock.ACTION_SKIP && end - start < minimum) {
                        return Validation(emptyList(), res.getString(R.string.sb_err_min_duration, label, draft.category.localizedLabel(res), minimum.toInt()))
                    }
                    BilibiliSponsorBlock.NewSegment(start, end, draft.category.key, draft.action)
                }
            }
            segments += segment
        }
        if (durationSec != null && durationSec > 0 && coverage(segments) > durationSec * MAX_COVERAGE_RATIO) {
            return Validation(emptyList(), res.getString(R.string.sb_err_coverage))
        }
        return Validation(segments, null)
    }

    /** 與服務端 exceedsSubmissionCoverage 一致：合併重疊區間後加總，排除 padding、整段標籤與時間點。 */
    private fun coverage(segments: List<BilibiliSponsorBlock.NewSegment>): Double {
        val ranges = segments
            .filter { it.category != CATEGORY_PADDING && it.end > it.start }
            .map { it.start to it.end }
            .sortedBy { it.first }
        var total = 0.0
        var currentStart = Double.NaN
        var currentEnd = Double.NaN
        for ((start, end) in ranges) {
            if (currentStart.isNaN() || start > currentEnd) {
                if (!currentStart.isNaN()) total += currentEnd - currentStart
                currentStart = start
                currentEnd = end
            } else if (end > currentEnd) {
                currentEnd = end
            }
        }
        if (!currentStart.isNaN()) total += currentEnd - currentStart
        return total
    }

    /** 同分類、重疊達較短片段 80% 視為可能重複，回傳描述；沒有則為 null。 */
    private fun duplicateOf(
        res: Context,
        segments: List<BilibiliSponsorBlock.NewSegment>,
        existing: List<BilibiliSponsorBlock.Segment>,
    ): String? {
        for (segment in segments) {
            val match = existing.firstOrNull { old ->
                old.category == segment.category && old.actionType == segment.actionType && when (segment.actionType) {
                    BilibiliSponsorBlock.ACTION_FULL -> true
                    BilibiliSponsorBlock.ACTION_POI -> kotlin.math.abs(old.start - segment.start) < 2.0
                    else -> {
                        val overlap = minOf(old.end.toDouble(), segment.end) - maxOf(old.start.toDouble(), segment.start)
                        val shorter = minOf(old.end - old.start, (segment.end - segment.start).toFloat())
                        shorter > 0 && overlap >= shorter * DUPLICATE_OVERLAP_RATIO
                    }
                }
            } ?: continue
            val label = ModuleSettings.skipVideoAdCategories.firstOrNull { it.key == match.category }?.localizedLabel(res) ?: match.category
            return res.getString(
                R.string.sb_confirm_duplicate,
                label,
                formatTime((match.start * 1000).toLong()),
                formatTime((match.end * 1000).toLong()),
                match.votes,
            )
        }
        return null
    }

    private fun submitAsync(
        activity: Activity,
        res: Context,
        prefs: SharedPreferences,
        identity: SkipVideoAdState.VideoIdentity,
        durationSec: Double,
        userId: String,
        segments: List<BilibiliSponsorBlock.NewSegment>,
        log: (String, Throwable?) -> Unit,
        onDone: (Boolean) -> Unit,
    ) {
        val appContext = activity.applicationContext
        Thread({
            val result = runCatching {
                BilibiliSponsorBlock.submit(identity.bvid, identity.cid, userId, durationSec, segments)
            }.getOrElse { error ->
                log("SponsorBlock submit failed", error)
                BilibiliSponsorBlock.SubmitResult(false, null, null, error.message ?: error.javaClass.simpleName)
            }
            log("SponsorBlock submit ${identity.bvid} cid=${identity.cid} n=${segments.size} -> ${result.httpStatusCode} ${result.message}", null)
            if (result.success) {
                SkipVideoAdState.refreshSegmentsForVideo(
                    identity = identity,
                    enabledCategories = ModuleSettings.getSkipVideoAdCache(prefs).enabledCategories,
                    log = log,
                )
            }
            mainHandler.post {
                val message = if (result.success) {
                    res.getString(R.string.sb_submit_success)
                } else {
                    res.getString(
                        R.string.sb_submit_failed,
                        result.httpStatusCode?.toString() ?: res.getString(R.string.sb_network_error),
                        result.message,
                    )
                }
                Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
                if (!activity.isFinishing && !activity.isDestroyed) onDone(result.success)
            }
        }, "bbzq-sb-submit").apply {
            isDaemon = true
            start()
        }
    }

    private fun timeRow(context: Context, res: Context, label: String, initial: String, onChange: (String) -> Unit) =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val input = EditText(context).apply {
                setText(initial)
                inputType = InputType.TYPE_CLASS_TEXT
                isSingleLine = true
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: android.text.Editable?) = onChange(s?.toString().orEmpty())
                })
            }
            addView(TextView(context).apply { text = label }, LinearLayout.LayoutParams(dp(context, 52), LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(smallButton(context, res.getString(R.string.sb_set_current)) {
                SkipVideoAdState.lastPlayback?.let { input.setText(formatTime(it.positionMs)) }
            })
        }

    private fun smallButton(context: Context, label: String, onClick: () -> Unit) = Button(context).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun note(context: Context, text: String) = TextView(context).apply {
        this.text = text
        textSize = 12f
        setPadding(0, dp(context, 8), 0, dp(context, 4))
    }

    internal fun formatTime(ms: Long): String {
        val totalTenths = (ms.coerceAtLeast(0L) + 50L) / 100L
        val minutes = totalTenths / 600L
        val seconds = (totalTenths % 600L) / 10.0
        return String.format(Locale.ROOT, "%d:%04.1f", minutes, seconds)
    }

    /** 支援「秒」「分:秒」「時:分:秒」，秒可帶小數。 */
    internal fun parseTime(raw: String): Double? {
        val parts = raw.trim().split(':')
        if (parts.isEmpty() || parts.size > 3 || parts.any { it.isBlank() }) return null
        var total = 0.0
        parts.forEachIndexed { index, part ->
            val value = part.trim().toDoubleOrNull() ?: return null
            if (value < 0 || (index > 0 && value >= 60)) return null
            total = total * 60 + value
        }
        return total
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()
}
